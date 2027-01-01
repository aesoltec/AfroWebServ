package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.ui.tools.HelpJsonExamples
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ToolPluginArchitectureTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun bundledToolAssetsDeserializeCleanly() {
        val candidateDirs = listOf(
            File("src/main/assets/tools"),
            File("app/src/main/assets/tools")
        )
        val dir = candidateDirs.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Dossier assets/tools introuvable depuis ${File(".").absolutePath}")

        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.sortedBy { it.name }.orEmpty()
        assertEquals(23, files.size)

        val defs = files.map { file ->
            json.decodeFromString(ToolDefinition.serializer(), file.readText(Charsets.UTF_8))
        }
        assertEquals(23, defs.size)

        // Toutes les catégories attendues sont représentées dans les 23 outils
        val categories = defs.map { it.category }.toSet()
        assertTrue(categories.contains(ToolCategory.RESEAU))
        assertTrue(categories.contains(ToolCategory.WEB_API))
        assertTrue(categories.contains(ToolCategory.BASE_DE_DONNEES))
        assertTrue(categories.contains(ToolCategory.INFRASTRUCTURE_AD))
        assertTrue(categories.contains(ToolCategory.SYSTEME))

        // Vérification d'outils clés parmi les 23 outils
        assertTrue(defs.any { it.id == "nmap_service_scan" })
        assertTrue(defs.any { it.id == "sqlmap_audit" })
        assertTrue(defs.any { it.id == "gobuster_dir" })
        assertTrue(defs.any { it.id == "jwt_token_check" })
        assertTrue(defs.any { it.id == "aircrack_wifi" })
        assertTrue(defs.any { it.id == "hydra_audit" })

        // Vérification de la bascule autonome 100% pour l'ensemble des 23 outils
        defs.forEach { tool ->
            val plan = ToolProfileRepository.resolveExecutionPlan(
                tool = tool,
                sshConfigured = false,
                localBinaryPresent = false
            )
            assertEquals("Outil ${tool.id} doit basculer vers NATIVE_KOTLIN", ExecutionMode.NATIVE_KOTLIN, plan.effectiveMode)
            assertTrue("Action native doit être renseignée pour ${tool.id}", plan.effectiveTool.nativeAction.isNotBlank())
        }

        val wordlistFile = listOf(
            File("src/main/assets/wordlists/common.txt"),
            File("app/src/main/assets/wordlists/common.txt")
        ).firstOrNull { it.exists() && it.isFile }
            ?: error("Fichier wordlists/common.txt introuvable")
        val wordlistEntries = wordlistFile.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(250, wordlistEntries.size)
    }

    @Test
    fun parameterValidatorBlocksInjectionAndBadInputs() {
        val params = listOf(
            ToolParameter(key = "url", label = "URL", type = ParameterType.URL, required = true),
            ToolParameter(key = "ports", label = "Ports", type = ParameterType.PORT_LIST, required = true),
            ToolParameter(key = "timeout", label = "Timeout", type = ParameterType.INTEGER, minInt = 100, maxInt = 5000),
            ToolParameter(key = "path", label = "Chemin", type = ParameterType.FILE_PATH, required = true)
        )

        val bad = ToolParameterValidator.validateAll(
            params,
            mapOf(
                "url" to "https://admin:secret@intranet.local",
                "ports" to "80; rm -rf /",
                "timeout" to "99999",
                "path" to "/etc/../shadow"
            )
        )
        assertFalse(bad.isValid)
        assertEquals(4, bad.errorsByKey.size)

        val good = ToolParameterValidator.validateAll(
            params,
            mapOf(
                "url" to "https://192.168.88.1:8443/status",
                "ports" to "22,80,443,8080-8082",
                "timeout" to "1500",
                "path" to "/etc/postgresql"
            )
        )
        assertTrue(good.isValid)
        assertEquals(listOf(22, 80, 443, 8080, 8081, 8082), ToolParameterValidator.parsePortList(good.normalizedValues["ports"]!!))
    }

    @Test
    fun commandTemplateBuilderQuotesAndTokenizesSafely() {
        val argv = CommandTemplateBuilder.buildLocalArgv(
            commandTemplate = "bin --target {{target}} --ports {{ports}}",
            values = mapOf("target" to "192.168.1.10", "ports" to "22,443")
        )
        assertEquals(listOf("bin", "--target", "192.168.1.10", "--ports", "22,443"), argv)

        val remote = CommandTemplateBuilder.buildRemoteCommand(
            commandTemplate = "audit.sh {{service}} {{dir}}",
            values = mapOf("service" to "postgresql", "dir" to "/etc/pg")
        )
        assertEquals("audit.sh 'postgresql' '/etc/pg'", remote)
    }

    @Test
    fun reportParserSupportsJsonXmlRegexAndRawText() {
        val baseTool = ToolDefinition(
            id = "test_tool",
            name = "Outil Test",
            category = ToolCategory.SYSTEME,
            description = "Test",
            executionMode = ExecutionMode.NATIVE_KOTLIN,
            commandTemplate = "noop",
            outputFormat = OutputFormat.JSON
        )

        val jsonOut = """{"summary":"OK","findings":[{"title":"HSTS absent","severity":"Moyen","details":"Header manquant","recommendation":"Activer HSTS"}]}"""
        val jsonReport = ToolReportParser.parse(baseTool, jsonOut)
        assertEquals(1, jsonReport.findings.size)
        assertEquals(FindingSeverity.MEDIUM, jsonReport.findings.first().severity)
        assertEquals(90, jsonReport.scorePercent)

        val xmlTool = baseTool.copy(outputFormat = OutputFormat.XML)
        val xmlOut = """<report><port portid="22" protocol="tcp" state="open"><service name="ssh"/></port><finding severity="Critique"><title>Telnet actif</title><recommendation>Couper Telnet</recommendation></finding></report>"""
        val xmlReport = ToolReportParser.parse(xmlTool, xmlOut)
        assertEquals(2, xmlReport.findings.size)
        assertTrue(xmlReport.findings.any { it.title == "Telnet actif" && it.severity == FindingSeverity.CRITICAL })

        val regexTool = baseTool.copy(
            outputFormat = OutputFormat.REGEX_LINES,
            regexRules = listOf(
                RegexParseRule(
                    pattern = "PermitRootLogin\\s+yes",
                    title = "Root SSH activé",
                    severity = FindingSeverity.CRITICAL,
                    recommendation = "Désactiver"
                )
            )
        )
        val regexReport = ToolReportParser.parse(regexTool, "PermitRootLogin yes\nPasswordAuthentication no")
        assertEquals(1, regexReport.findings.size)
        assertEquals(FindingSeverity.CRITICAL, regexReport.findings.first().severity)

        val rawTool = baseTool.copy(outputFormat = OutputFormat.RAW_TEXT)
        val rawReport = ToolReportParser.parse(rawTool, "=== SECTION 1 ===\nService OK")
        assertEquals(1, rawReport.findings.size)
        assertEquals("SECTION 1", rawReport.findings.first().title)
    }

    @Test
    fun helpScreenJsonExamplesAreValid() {
        val examples = listOf(
            HelpJsonExamples.standardPingCurlJson,
            HelpJsonExamples.nativeHttpJson,
            HelpJsonExamples.localArm64Json,
            HelpJsonExamples.remoteSshJson,
            HelpJsonExamples.webDirFuzzJson
        )
        val parsed = examples.map { raw ->
            json.decodeFromString(ToolDefinition.serializer(), raw)
        }
        assertEquals(5, parsed.size)
        assertEquals(ExecutionMode.REMOTE_SSH, parsed[0].executionMode)
        assertEquals(ExecutionMode.NATIVE_KOTLIN, parsed[1].executionMode)
        assertEquals(ExecutionMode.LOCAL_BINARY_ARM64, parsed[2].executionMode)
        assertEquals(ExecutionMode.REMOTE_SSH, parsed[3].executionMode)
        assertEquals(ExecutionMode.NATIVE_KOTLIN, parsed[4].executionMode)
        parsed.forEach { def ->
            val validation = ToolParameterValidator.validateAll(def.parameters, emptyMap())
            assertTrue("Paramètres par défaut invalides pour ${def.id}", validation.isValid)
        }
    }

    @Test
    fun nativeHttpHeaderAuditDetectsHeadersAndCookies() = runBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val port = server.address.port
        server.createContext("/check") { exchange ->
            exchange.responseHeaders.add("Content-Security-Policy", "default-src 'self'")
            exchange.responseHeaders.add("X-Frame-Options", "DENY")
            exchange.responseHeaders.add("X-Content-Type-Options", "nosniff")
            exchange.responseHeaders.add("Referrer-Policy", "strict-origin-when-cross-origin")
            exchange.responseHeaders.add("Set-Cookie", "SESSIONID=abc123; Path=/")
            val body = "OK".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val tool = ToolDefinition(
                id = "test_http",
                name = "Test HTTP",
                category = ToolCategory.WEB_API,
                description = "Test",
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = "http_tls_headers",
                commandTemplate = "native-http-tls --url {{url}}",
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val executor = NativeDiagnosticExecutor()
            val result = executor.execute(
                tool = tool,
                validatedParams = mapOf(
                    "url" to "http://127.0.0.1:$port/check",
                    "timeout_ms" to "4000",
                    "follow_redirects" to "true"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, result.status)
            val report = ToolReportParser.parse(tool, result.rawOutput, result.status)
            assertTrue(report.findings.any { it.title.contains("Content-Security-Policy configurée") })
            assertTrue(report.findings.any { it.title.contains("Protection Clickjacking active") })
            assertTrue(report.findings.any { it.title.contains("Cookie « SESSIONID » sans attribut(s)") })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun nativeTcpPortInventoryDetectsOpenAndClosedPorts() = runBlocking {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { openSocket ->
            val openPort = openSocket.localPort
            val closedPort = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { tmp -> tmp.localPort }

            val tool = ToolDefinition(
                id = "test_tcp",
                name = "Test TCP",
                category = ToolCategory.RESEAU,
                description = "Test",
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = "tcp_dns_inventory",
                commandTemplate = "native-tcp-dns --target {{target}} --ports {{ports}}",
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val executor = NativeDiagnosticExecutor()
            val result = executor.execute(
                tool = tool,
                validatedParams = mapOf(
                    "target" to "127.0.0.1",
                    "ports" to "$openPort,$closedPort",
                    "timeout_ms" to "500",
                    "reverse_dns" to "false"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, result.status)
            val report = ToolReportParser.parse(tool, result.rawOutput, result.status)
            assertTrue(report.findings.any { it.title.contains("Port $openPort/tcp ouvert") })
            assertFalse(report.findings.any { it.title.contains("Port $closedPort/tcp ouvert") })
        }
    }

    @Test
    fun toolPackImporterValidatesJsonAndZipIntoCustomTools() {
        val tempRoot = Files.createTempDirectory("afro_pack_test").toFile()
        val extDir = File(tempRoot, "custom_tools")
        val internalDir = File(tempRoot, "tools")

        try {
            val zipOut = ByteArrayOutputStream()
            ZipOutputStream(zipOut).use { zos ->
                zos.putNextEntry(ZipEntry("pack/zip_ping.json"))
                zos.write(HelpJsonExamples.standardPingCurlJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("../evil_traversal.json"))
                zos.write(HelpJsonExamples.nativeHttpJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("pack/broken.json"))
                zos.write("{ invalid json".toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("__MACOSX/._zip_ping.json"))
                zos.write("ignored".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val result = ToolProfileRepository.importPackIntoDirectories(
                items = listOf(
                    NamedPackBytes("pack_outils.zip", zipOut.toByteArray()),
                    NamedPackBytes("direct_http.json", HelpJsonExamples.nativeHttpJson.toByteArray(Charsets.UTF_8))
                ),
                externalCustomToolsDir = extDir,
                internalToolsDir = internalDir
            )

            assertEquals(2, result.importedTools.size)
            assertEquals(2, result.reloadedTotalCount)
            assertEquals(1, result.skippedEntries.size)
            assertTrue(File(extDir, "custom_ping_curl_headers.json").exists())
            assertTrue(File(extDir, "custom_api_tls_check.json").exists())
            assertFalse(File(tempRoot, "evil_traversal.json").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun linuxProvisioningConfigValidatesAndBuildsRemoteSshTool() {
        val aptConfig = LinuxProvisioningConfig(
            preset = ProvisioningPreset.APT_PACKAGES,
            packagesList = "curl, dnsutils jq openssl"
        )
        assertEquals(null, aptConfig.validate())
        assertEquals(
            "sudo apt update && sudo apt install -y curl dnsutils jq openssl",
            aptConfig.buildEffectiveCommand()
        )
        val aptTool = aptConfig.toToolDefinition()
        assertEquals(ExecutionMode.REMOTE_SSH, aptTool.executionMode)
        assertEquals(aptConfig.buildEffectiveCommand(), aptTool.commandTemplate)

        val badApt = LinuxProvisioningConfig(
            preset = ProvisioningPreset.APT_PACKAGES,
            packagesList = "curl; rm -rf /"
        )
        assertTrue(badApt.validate() != null)

        val scriptConfig = LinuxProvisioningConfig(
            preset = ProvisioningPreset.REMOTE_SCRIPT,
            scriptPath = "~/setup_tools.sh"
        )
        assertEquals(null, scriptConfig.validate())
        assertTrue(scriptConfig.buildEffectiveCommand().contains("\$HOME/setup_tools.sh"))

        val badScript = LinuxProvisioningConfig(
            preset = ProvisioningPreset.REMOTE_SCRIPT,
            scriptPath = "../../etc/passwd"
        )
        assertTrue(badScript.validate() != null)
    }

    @Test
    fun toolCategorySerializerNormalizesFrenchEnumAndUnknownLabels() {
        val samples = listOf(
            "Infrastructure / AD" to ToolCategory.INFRASTRUCTURE_AD,
            "INFRASTRUCTURE" to ToolCategory.INFRASTRUCTURE_AD,
            "Web / API" to ToolCategory.WEB_API,
            "WEB" to ToolCategory.WEB_API,
            "Base de données" to ToolCategory.BASE_DE_DONNEES,
            "DATABASE" to ToolCategory.BASE_DE_DONNEES,
            "Réseau" to ToolCategory.RESEAU,
            "NETWORK" to ToolCategory.RESEAU,
            "Système" to ToolCategory.SYSTEME,
            "SYSTEM" to ToolCategory.SYSTEME,
            "Categorie Inconnue 2027" to ToolCategory.SYSTEME
        )

        samples.forEachIndexed { idx, (rawCat, expectedCat) ->
            val payload = """
                {
                  "id": "cat_test_$idx",
                  "name": "Outil $idx",
                  "category": "$rawCat",
                  "executionMode": "REMOTE_SSH",
                  "unknownExtraField": "ignored"
                }
            """.trimIndent()
            val validated = ToolProfileRepository.validateToolDefinition(payload)
            assertTrue("Échec parsing pour catégorie « $rawCat » : ${validated.exceptionOrNull()}", validated.isSuccess)
            assertEquals("Catégorie attendue pour « $rawCat »", expectedCat, validated.getOrThrow().category)
        }
    }

    @Test
    fun executionPlanRedirectsSshAndMissingArm64ToAutonomousNative() {
        val sshDbTool = ToolDefinition(
            id = "ssh_db",
            name = "Audit SGBD",
            category = ToolCategory.BASE_DE_DONNEES,
            executionMode = ExecutionMode.REMOTE_SSH,
            commandTemplate = "psql -c 'select 1'"
        )
        val dbPlan = ToolProfileRepository.resolveExecutionPlan(
            tool = sshDbTool,
            sshConfigured = false,
            localBinaryPresent = false
        )
        assertEquals(ExecutionMode.NATIVE_KOTLIN, dbPlan.effectiveMode)
        assertEquals(ToolProfileRepository.ACTION_WEB_DB_PARAM, dbPlan.effectiveTool.nativeAction)
        assertEquals(OutputFormat.JSON, dbPlan.effectiveTool.outputFormat)
        assertTrue(dbPlan.redirectReason != null)

        val missingArmTool = ToolDefinition(
            id = "gobuster_missing",
            name = "Gobuster Dir",
            category = ToolCategory.WEB_API,
            executionMode = ExecutionMode.LOCAL_BINARY_ARM64,
            binaryName = "libgobuster.so",
            commandTemplate = "gobuster dir -u {{url}} -w {{wordlist}}"
        )
        val fuzzPlan = ToolProfileRepository.resolveExecutionPlan(
            tool = missingArmTool,
            sshConfigured = false,
            localBinaryPresent = false
        )
        assertEquals(ExecutionMode.NATIVE_KOTLIN, fuzzPlan.effectiveMode)
        assertEquals(ToolProfileRepository.ACTION_WEB_DIR_FUZZ, fuzzPlan.effectiveTool.nativeAction)
    }

    @Test
    fun nativeExecutorAuditsJwtWebFuzzerDbErrorsAndTcpBanners() = runBlocking {
        // 1. Serveur HTTP local pour JWT, Web Fuzzer et Diagnostic SGBD
        val httpServer = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val httpPort = httpServer.address.port
        httpServer.createContext("/admin") { ex ->
            val body = "Admin Panel".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        httpServer.createContext("/login") { ex ->
            ex.responseHeaders.add("Location", "/auth/login")
            ex.sendResponseHeaders(302, -1)
        }
        httpServer.createContext("/.env") { ex ->
            ex.sendResponseHeaders(403, -1)
        }
        httpServer.createContext("/api/items") { ex ->
            val query = ex.requestURI.rawQuery.orEmpty()
            val body = if (query.contains("%27") || query.contains("'")) {
                "You have an error in your SQL syntax; check the manual that corresponds to your MySQL server version".toByteArray()
            } else {
                """{"items":[]}""".toByteArray()
            }
            ex.sendResponseHeaders(if (query.contains("%27") || query.contains("'")) 500 else 200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        httpServer.createContext("/") { ex ->
            ex.sendResponseHeaders(404, -1)
        }
        httpServer.start()

        // 2. Serveur TCP local émettant une bannière SSH simulée pour tester le banner grabbing
        val bannerSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val bannerPort = bannerSocket.localPort
        val acceptThread = Thread {
            while (!bannerSocket.isClosed) {
                runCatching {
                    bannerSocket.accept().use { client ->
                        client.getOutputStream().write("SSH-2.0-OpenSSH_9.6p1\r\n".toByteArray(Charsets.US_ASCII))
                        client.getOutputStream().flush()
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val executor = NativeDiagnosticExecutor()

            // Test JWT (header {"alg":"none","typ":"JWT"}, payload {"sub":"123","password":"secret","exp":1700000000})
            val jwt = "eyJhbGciOiJub25lIiwidHlwIjoiSldUIn0.eyJzdWIiOiIxMjMiLCJwYXNzd29yZCI6InNlY3JldCIsImV4cCI6MTcwMDAwMDAwMH0."
            val jwtTool = ToolDefinition(
                id = "test_jwt",
                name = "Test JWT",
                category = ToolCategory.WEB_API,
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = ToolProfileRepository.ACTION_HTTP_TLS,
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val jwtRes = executor.execute(
                tool = jwtTool,
                validatedParams = mapOf("url" to "http://127.0.0.1:$httpPort/admin", "jwt_token" to jwt),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, jwtRes.status)
            val jwtReport = ToolReportParser.parse(jwtTool, jwtRes.rawOutput, jwtRes.status)
            assertTrue(jwtReport.findings.any { it.title.contains("Analyse JWT") && it.severity == FindingSeverity.CRITICAL })

            // Test Web Fuzzer (avec wordlist temporaire)
            val wlFile = Files.createTempFile("afro_wl", ".txt").toFile()
            wlFile.writeText("admin\nlogin\n.env\ninexistant\n")
            try {
                val fuzzTool = ToolDefinition(
                    id = "test_fuzz",
                    name = "Test Fuzzer",
                    category = ToolCategory.WEB_API,
                    executionMode = ExecutionMode.NATIVE_KOTLIN,
                    nativeAction = ToolProfileRepository.ACTION_WEB_DIR_FUZZ,
                    outputFormat = OutputFormat.JSON,
                    requiresScopeAuthorization = false
                )
                val fuzzRes = executor.execute(
                    tool = fuzzTool,
                    validatedParams = mapOf(
                        "url" to "http://127.0.0.1:$httpPort",
                        "wordlist" to wlFile.absolutePath,
                        "concurrency" to "5"
                    ),
                    scopePolicy = null,
                    authorizationConfirmed = true
                )
                assertEquals(ToolRunStatus.COMPLETED, fuzzRes.status)
                val fuzzReport = ToolReportParser.parse(fuzzTool, fuzzRes.rawOutput, fuzzRes.status)
                assertTrue(fuzzReport.findings.any { it.title == "HTTP 200 sur /admin" })
                assertTrue(fuzzReport.findings.any { it.title == "HTTP 302 sur /login" })
                assertTrue(fuzzReport.findings.any { it.title == "HTTP 403 sur /.env" })
                assertFalse(fuzzReport.findings.any { it.title.contains("/inexistant") })
            } finally {
                wlFile.delete()
            }

            // Test Diagnostic Paramètres Web & SGBD
            val dbTool = ToolDefinition(
                id = "test_db_param",
                name = "Test DB Param",
                category = ToolCategory.BASE_DE_DONNEES,
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = ToolProfileRepository.ACTION_WEB_DB_PARAM,
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val dbRes = executor.execute(
                tool = dbTool,
                validatedParams = mapOf(
                    "url" to "http://127.0.0.1:$httpPort/api/items?id=1",
                    "param_name" to "id",
                    "ports" to "$bannerPort"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, dbRes.status)
            val dbReport = ToolReportParser.parse(dbTool, dbRes.rawOutput, dbRes.status)
            assertTrue(dbReport.findings.any { it.title.contains("MySQL") && it.severity == FindingSeverity.CRITICAL })

            // Test Banner Grabbing TCP
            val tcpTool = ToolDefinition(
                id = "test_banner",
                name = "Test Banner",
                category = ToolCategory.RESEAU,
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = ToolProfileRepository.ACTION_TCP_DNS,
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val tcpRes = executor.execute(
                tool = tcpTool,
                validatedParams = mapOf(
                    "target" to "127.0.0.1",
                    "ports" to "$bannerPort",
                    "reverse_dns" to "false"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, tcpRes.status)
            val tcpReport = ToolReportParser.parse(tcpTool, tcpRes.rawOutput, tcpRes.status)
            assertTrue(tcpReport.findings.any { it.details.contains("SSH-2.0-OpenSSH_9.6p1") })
        } finally {
            httpServer.stop(0)
            runCatching { bannerSocket.close() }
            acceptThread.interrupt()
        }
    }
}
