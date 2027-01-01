package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import android.util.Base64
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.password.PasswordUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.File
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Security
import java.util.concurrent.TimeUnit

/**
 * Moteur 3 : Orchestrateur distant via SSHJ.
 * - Authentification par clé privée déchiffrée uniquement en mémoire depuis Android Keystore.
 * - Vérification TOFU (Trust-On-First-Use) de l'empreinte SHA-256 de l'hôte distant.
 * - Streaming en direct de stdout/stderr + téléchargement SFTP du fichier de résultat si configuré.
 */
class RemoteSshExecutor(
    private val context: Context,
    private val vault: SshCredentialVault = SshCredentialVault(context)
) : ToolExecutor {

    private val _executionState = MutableStateFlow(ToolExecutionState())
    override val executionState: StateFlow<ToolExecutionState> = _executionState.asStateFlow()

    @Volatile
    private var activeClient: SSHClient? = null

    @Volatile
    private var activeCommand: Session.Command? = null

    @Volatile
    private var cancelledByUser: Boolean = false

    override suspend fun execute(
        tool: ToolDefinition,
        validatedParams: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        cancelledByUser = false
        val startMs = System.currentTimeMillis()
        val sshConfig = vault.load()

        _executionState.value = ToolExecutionState(
            status = ToolRunStatus.RUNNING,
            progress = 0.05f,
            consoleLines = listOf("[SSH] Initialisation de la session vers ${sshConfig.host.ifBlank { "?" }}:${sshConfig.port}…"),
            startedAtMs = startMs
        )

        if (!sshConfig.isConfigured) {
            val msg = "Profil SSH incomplet : configurez l'hôte, l'utilisateur et la clé privée (Keystore)."
            appendConsole("[ERREUR] $msg")
            _executionState.update {
                it.copy(status = ToolRunStatus.FAILED, errorMessage = msg, finishedAtMs = System.currentTimeMillis())
            }
            return@withContext ToolExecutionResult(
                status = ToolRunStatus.FAILED,
                rawOutput = "",
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = msg
            )
        }

        if (tool.requiresScopeAuthorization) {
            if (!authorizationConfirmed) {
                val msg = "Confirmation explicite d'autorisation requise avant tout contrôle."
                appendConsole("[ERREUR] $msg")
                _executionState.update {
                    it.copy(status = ToolRunStatus.FAILED, errorMessage = msg, finishedAtMs = System.currentTimeMillis())
                }
                return@withContext ToolExecutionResult(
                    status = ToolRunStatus.FAILED,
                    rawOutput = "",
                    consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                    errorMessage = msg
                )
            }
            val scopedTarget = validatedParams["url"]?.takeIf { it.isNotBlank() }
                ?: validatedParams["target"]?.takeIf { it.isNotBlank() }
            if (scopedTarget != null) {
                val scopeCheck = ScopePolicyValidator.validateTarget(
                    rawTarget = scopedTarget,
                    scope = scopePolicy,
                    explicitAuthorizationConfirmed = authorizationConfirmed,
                    resolveDns = false
                )
                if (!scopeCheck.allowed) {
                    val msg = scopeCheck.rejectionReason ?: "Cible hors périmètre autorisé."
                    appendConsole("[ERREUR] $msg")
                    _executionState.update {
                        it.copy(status = ToolRunStatus.FAILED, errorMessage = msg, finishedAtMs = System.currentTimeMillis())
                    }
                    return@withContext ToolExecutionResult(
                        status = ToolRunStatus.FAILED,
                        rawOutput = "",
                        consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                        errorMessage = msg
                    )
                }
            }
        }

        ensureBouncyCastleTailProvider()

        val client = SSHClient(DefaultConfig())
        activeClient = client

        try {
            client.connectTimeout = 10_000
            client.timeout = (tool.timeoutSeconds.coerceIn(10, 300)) * 1000

            client.addHostKeyVerifier(object : HostKeyVerifier {
                override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                    val actualFp = sha256Fingerprint(key)
                    val pinned = sshConfig.expectedHostFingerprintSha256.trim()
                    if (pinned.isBlank()) {
                        appendConsole("[SSH-TOFU] Empreinte hôte enregistrée : $actualFp")
                        vault.updatePinnedFingerprint(sshConfig.host, sshConfig.port, actualFp)
                        return true
                    }
                    val ok = pinned == actualFp
                    if (!ok) {
                        appendConsole("[ALERTE MITM] Empreinte attendue=$pinned, reçue=$actualFp")
                    } else {
                        appendConsole("[SSH] Empreinte hôte vérifiée : $actualFp")
                    }
                    return ok
                }

                override fun findExistingAlgorithms(hostname: String, port: Int): MutableList<String> =
                    mutableListOf()
            })

            appendConsole("[SSH] Connexion TCP vers ${sshConfig.host}:${sshConfig.port}…")
            client.connect(sshConfig.host, sshConfig.port)
            _executionState.update { it.copy(progress = 0.2f) }

            val keyProvider = if (sshConfig.passphrase.isNotBlank()) {
                client.loadKeys(sshConfig.privateKeyPem, null, PasswordUtils.createOneOff(sshConfig.passphrase.toCharArray()))
            } else {
                client.loadKeys(sshConfig.privateKeyPem, null, null as net.schmizz.sshj.userauth.password.PasswordFinder?)
            }

            appendConsole("[SSH] Authentification par clé publique (${sshConfig.username})…")
            client.authPublickey(sshConfig.username, keyProvider)
            _executionState.update { it.copy(progress = 0.35f) }

            val renderedCmd = CommandTemplateBuilder.buildRemoteCommand(tool.commandTemplate, validatedParams)
            appendConsole("[SSH] Exécution de l'outil : ${tool.name}")

            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()
            var exitStatus: Int? = null

            client.startSession().use { session ->
                val cmd = session.exec(renderedCmd)
                activeCommand = cmd

                coroutineScope {
                    val outJob = async(Dispatchers.IO) {
                        cmd.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                            lines.forEach { line ->
                                val safeLine = SarifAndReportExporter.redactSecrets(line)
                                stdoutBuilder.append(safeLine).append('\n')
                                appendConsole(safeLine)
                            }
                        }
                    }
                    val errJob = async(Dispatchers.IO) {
                        cmd.errorStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                            lines.forEach { line ->
                                val safeLine = SarifAndReportExporter.redactSecrets(line)
                                stderrBuilder.append(safeLine).append('\n')
                                appendConsole("[stderr] $safeLine")
                            }
                        }
                    }
                    cmd.join(tool.timeoutSeconds.toLong().coerceIn(10L, 300L), TimeUnit.SECONDS)
                    awaitAll(outJob, errJob)
                    exitStatus = cmd.exitStatus
                }
            }

            var downloadedPath: String? = null
            val renderedResultPath = CommandTemplateBuilder.renderPathTemplate(tool.resultFilePath, validatedParams)
            if (renderedResultPath.isNotBlank() && !cancelledByUser) {
                require(!renderedResultPath.contains("..")) { "Chemin SFTP interdit (..)." }
                _executionState.update { it.copy(progress = 0.85f) }
                appendConsole("[SFTP] Téléchargement du fichier résultat : $renderedResultPath…")
                val outDir = File(context.filesDir, "tool_artifacts").apply { mkdirs() }
                val safeName = File(renderedResultPath).name
                    .replace("..", "")
                    .replace('/', '_')
                    .ifBlank { "${tool.id}_result.txt" }
                val localFile = File(outDir, "${System.currentTimeMillis()}_$safeName")
                client.newSFTPClient().use { sftp ->
                    val attrs = sftp.stat(renderedResultPath)
                    require(attrs.size <= MAX_SFTP_DOWNLOAD_BYTES) {
                        "Fichier SFTP trop volumineux (${attrs.size} octets > 5 Mo)."
                    }
                    sftp.get(renderedResultPath, localFile.absolutePath)
                }
                downloadedPath = localFile.absolutePath
                appendConsole("[SFTP] Fichier rapatrié (${localFile.length()} octets).")
            }

            val rawOutput = SarifAndReportExporter.redactSecrets(
                buildString {
                    if (stdoutBuilder.isNotEmpty()) append(stdoutBuilder.toString().trimEnd())
                    if (stderrBuilder.isNotEmpty()) {
                        if (isNotEmpty()) append("\n")
                        append(stderrBuilder.toString().trimEnd())
                    }
                    if (downloadedPath != null) {
                        val artifactFile = File(downloadedPath)
                        if (artifactFile.exists() && artifactFile.length() <= 512_000L) {
                            val content = runCatching { artifactFile.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
                            if (content.isNotBlank()) {
                                if (isNotEmpty()) append("\n")
                                append(content)
                            }
                        }
                    }
                }
            )

            val finishedMs = System.currentTimeMillis()
            val status = when {
                cancelledByUser -> ToolRunStatus.CANCELLED
                exitStatus == null || exitStatus == 0 -> ToolRunStatus.COMPLETED
                else -> ToolRunStatus.FAILED
            }

            appendConsole("[SSH] Terminé (exit=${exitStatus ?: 0}) en ${finishedMs - startMs} ms.")
            _executionState.update {
                it.copy(
                    status = status,
                    progress = if (status == ToolRunStatus.COMPLETED) 1f else it.progress,
                    rawOutput = rawOutput,
                    downloadedArtifactPath = downloadedPath,
                    errorMessage = if (status == ToolRunStatus.FAILED) "Code retour SSH : $exitStatus" else null,
                    finishedAtMs = finishedMs
                )
            }

            ToolExecutionResult(
                status = status,
                rawOutput = rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = _executionState.value.errorMessage,
                downloadedArtifactPath = downloadedPath,
                durationMs = finishedMs - startMs
            )
        } catch (ce: CancellationException) {
            val finishedMs = System.currentTimeMillis()
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.CANCELLED,
                    errorMessage = "Session SSH annulée.",
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.CANCELLED,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = "Session SSH annulée.",
                durationMs = finishedMs - startMs
            )
        } catch (ex: Exception) {
            val finishedMs = System.currentTimeMillis()
            val msg = ex.message ?: "Erreur SSH"
            appendConsole("[ERREUR SSH] $msg")
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.FAILED,
                    errorMessage = msg,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.FAILED,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = msg,
                durationMs = finishedMs - startMs
            )
        } finally {
            activeCommand = null
            activeClient = null
            runCatching { client.disconnect() }
            runCatching { client.close() }
        }
    }

    override fun stop() {
        cancelledByUser = true
        appendConsole("[SSH] Interruption de la session distante demandée…")
        runCatching { activeCommand?.close() }
        runCatching { activeClient?.disconnect() }
    }

    private fun sha256Fingerprint(key: PublicKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP).trimEnd('=')
    }

    private fun ensureBouncyCastleTailProvider() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    private fun appendConsole(line: String) {
        _executionState.update { current ->
            current.copy(consoleLines = (current.consoleLines + line).takeLast(1500))
        }
    }

    companion object {
        private const val MAX_SFTP_DOWNLOAD_BYTES = 5L * 1024L * 1024L
    }
}
