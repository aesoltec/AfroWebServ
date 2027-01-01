package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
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
        coerceInputValues = true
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
        assertEquals(9, files.size)

        val defs = files.map { file ->
            json.decodeFromString(ToolDefinition.serializer(), file.readText(Charsets.UTF_8))
        }
        assertTrue(defs.any { it.id == "http_tls_headers_audit" && it.executionMode == ExecutionMode.NATIVE_KOTLIN })
        assertTrue(defs.any { it.id == "network_tcp_dns_inventory" && it.executionMode == ExecutionMode.NATIVE_KOTLIN })
        assertTrue(defs.any { it.id == "web_dir_api_fuzzer" && it.executionMode == ExecutionMode.NATIVE_KOTLIN && it.nativeAction == "web_dir_enum" })
        assertTrue(defs.any { it.id == "database_web_error_diagnostic" && it.executionMode == ExecutionMode.NATIVE_KOTLIN && it.nativeAction == "web_db_diagnostic" })
        assertTrue(defs.any { it.id == "infra_ad_network_audit" && it.executionMode == ExecutionMode.NATIVE_KOTLIN && it.nativeAction == "tcp_dns_inventory" })
        assertTrue(defs.any { it.id == "arm64_php_cli_runtime_check" && it.executionMode == ExecutionMode.LOCAL_BINARY_ARM64 })
        assertTrue(defs.any { it.id == "ssh_database_posture_audit" && it.executionMode == ExecutionMode.REMOTE_SSH })
        assertTrue(defs.any { it.id == "ssh_infra_ad_hardening_audit" && it.executionMode == ExecutionMode.REMOTE_SSH })
        assertTrue(defs.any { it.id == "ssh_linux_ping_curl_headers" && it.executionMode == ExecutionMode.REMOTE_SSH })

        val nativeCategories = defs.filter { it.executionMode == ExecutionMode.NATIVE_KOTLIN }.map { it.category }.toSet()
        assertTrue(ToolCategory.RESEAU in nativeCategories)
        assertTrue(ToolCategory.WEB_API in nativeCategories)
        assertTrue(ToolCategory.BASE_DE_DONNEES in nativeCategories)
        assertTrue(ToolCategory.INFRASTRUCTURE_AD in nativeCategories)
    }

    @Test
    fun embeddedWordlistContains250UniquePaths() {
        val candidateFiles = listOf(
            File("src/main/assets/wordlists/common.txt"),
            File("app/src/main/assets/wordlists/common.txt")
        )
        val wordlistFile = candidateFiles.firstOrNull { it.exists() && it.isFile }
            ?: error("Fichier assets/wordlists/common.txt introuvable")
        val lines = wordlistFile.readLines(Charsets.UTF_8)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        assertEquals(250, lines.size)
        assertEquals(250, lines.distinct().size)
        assertTrue("/admin" in lines)
        assertTrue("/.env" in lines)
        assertTrue("/graphql" in lines)
    }

    @Test
    fun categorySerializerNormalizesFrenchEnglishSpacesAndFallback() {
        val samples = mapOf(
            "Infrastructure / AD" to ToolCategory.INFRASTRUCTURE_AD,
            "INFRASTRUCTURE" to ToolCategory.INFRASTRUCTURE_AD,
            "Web / API" to ToolCategory.WEB_API,
            "WEB" to ToolCategory.WEB_API,
            "Base de données" to ToolCategory.BASE_DE_DONNEES,
            "Base de donnees" to ToolCategory.BASE_DE_DONNEES,
            "DATABASE" to ToolCategory.BASE_DE_DONNEES,
            "Réseau" to ToolCategory.RESEAU,
            "Reseau" to ToolCategory.RESEAU,
            "NETWORK" to ToolCategory.RESEAU,
            "Système" to ToolCategory.SYSTEME,
            "SYSTEM" to ToolCategory.SYSTEME,
            "Catégorie Inconnue XYZ" to ToolCategory.SYSTEME
        )
        samples.forEach { (rawCat, expected) ->
            val payload = """
                {
                  "id": "cat_test",
                  "name": "Test Cat",
                  "category": "$rawCat",
                  "description": "Desc",
                  "executionMode": "REMOTE_SSH",
                  "commandTemplate": "echo ok",
                  "outputFormat": "RAW_TEXT",
                  "unknownExtraField": 123
                }
            """.trimIndent()
            val parsed = ToolProfileRepository.validateToolDefinition(payload).getOrThrow()
            assertEquals("Échec normalisation pour « $rawCat »", expected, parsed.category)
        }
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
            HelpJsonExamples.webDirEnumJson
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

            val bannerThread = Thread {
                runCatching {
                    openSocket.accept().use { client ->
                        client.getOutputStream().write("SSH-2.0-OpenSSH_9.6_Test\r\n".toByteArray(Charsets.US_ASCII))
                        client.getOutputStream().flush()
                    }
                }
            }.apply { isDaemon = true; start() }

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
                    "timeout_ms" to "700",
                    "reverse_dns" to "false",
                    "grab_banners" to "true",
                    "scan_lan" to "false"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            bannerThread.join(500)
            assertEquals(ToolRunStatus.COMPLETED, result.status)
            val report = ToolReportParser.parse(tool, result.rawOutput, result.status)
            val openFinding = report.findings.firstOrNull { it.title.contains("Port $openPort/tcp ouvert") }
            assertTrue(openFinding != null)
            assertTrue(openFinding!!.details.contains("SSH-2.0-OpenSSH_9.6_Test"))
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
    fun nativeHttpAuditBlocksOutOfScopeRedirects() = runBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val port = server.address.port
        server.createContext("/start") { exchange ->
            exchange.responseHeaders.add("Location", "http://169.254.169.254/latest/meta-data/")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        try {
            val tool = ToolDefinition(
                id = "test_http_redirect",
                name = "Test Redirect",
                category = ToolCategory.WEB_API,
                description = "Test",
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = "http_tls_headers",
                commandTemplate = "native-http-tls --url {{url}}",
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = true
            )
            val initialUrl = "http://127.0.0.1:$port/start"
            val executor = NativeDiagnosticExecutor { rawTarget, scope, confirmed, resolveDns ->
                if (rawTarget == initialUrl) {
                    ScopeValidationResult(allowed = true, normalizedTarget = "127.0.0.1", matchedRule = "test-initial")
                } else {
                    ScopePolicyValidator.validateTarget(rawTarget, scope, confirmed, resolveDns)
                }
            }
            val result = executor.execute(
                tool = tool,
                validatedParams = mapOf(
                    "url" to initialUrl,
                    "timeout_ms" to "4000",
                    "follow_redirects" to "true"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.FAILED, result.status)
            assertTrue(result.errorMessage.orEmpty().contains("Redirection bloquée"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun portParserNormalizesWhitespaceAndRepoRejectsInvalidProfiles() {
        assertEquals(
            listOf(8000, 8001, 8002, 8003, 443),
            ToolParameterValidator.parsePortList("8000 - 8003, 443")
        )

        val badBinary = """
            {
              "id": "bad_bin",
              "name": "Bad Bin",
              "category": "SYSTEME",
              "description": "Test",
              "executionMode": "LOCAL_BINARY_ARM64",
              "binaryName": "../sh",
              "commandTemplate": "sh -c id"
            }
        """.trimIndent()
        assertTrue(ToolProfileRepository.validateToolDefinition(badBinary).isFailure)

        val badNativeAction = """
            {
              "id": "bad_native",
              "name": "Bad Native",
              "category": "WEB_API",
              "description": "Test",
              "executionMode": "NATIVE_KOTLIN",
              "nativeAction": "unknown_action",
              "commandTemplate": "noop"
            }
        """.trimIndent()
        assertTrue(ToolProfileRepository.validateToolDefinition(badNativeAction).isFailure)

        val badRegex = """
            {
              "id": "bad_regex",
              "name": "Bad Regex",
              "category": "SYSTEME",
              "description": "Test",
              "executionMode": "REMOTE_SSH",
              "commandTemplate": "id",
              "outputFormat": "REGEX_LINES",
              "regexRules": [
                { "pattern": "[unclosed", "title": "Oops", "severity": "LOW" }
              ]
            }
        """.trimIndent()
        assertTrue(ToolProfileRepository.validateToolDefinition(badRegex).isFailure)
    }

    @Test
    fun autonomousResolverAdaptsUnconfiguredSshAndMissingBinaryProfiles() {
        val sshDbTool = ToolDefinition(
            id = "ssh_db",
            name = "Audit SGBD",
            category = ToolCategory.BASE_DE_DONNEES,
            description = "Audit DB",
            executionMode = ExecutionMode.REMOTE_SSH,
            commandTemplate = "psql -l",
            outputFormat = OutputFormat.REGEX_LINES
        )
        val adaptedDb = AutonomousToolResolver.adapt(
            tool = sshDbTool,
            params = emptyMap(),
            sshConfigured = false,
            arm64BinaryAvailable = false
        )
        assertTrue(adaptedDb.wasAdapted)
        assertEquals(ExecutionMode.NATIVE_KOTLIN, adaptedDb.effectiveTool.executionMode)
        assertEquals(OutputFormat.JSON, adaptedDb.effectiveTool.outputFormat)
        assertEquals("tcp_dns_inventory", adaptedDb.effectiveTool.nativeAction)
        assertTrue(adaptedDb.effectiveParams["ports"].orEmpty().contains("5432"))

        val arm64Tool = ToolDefinition(
            id = "arm64_php",
            name = "PHP CLI",
            category = ToolCategory.SYSTEME,
            description = "PHP",
            executionMode = ExecutionMode.LOCAL_BINARY_ARM64,
            binaryName = "libphp.so",
            commandTemplate = "libphp.so -v",
            outputFormat = OutputFormat.RAW_TEXT
        )
        val adaptedArm64 = AutonomousToolResolver.adapt(
            tool = arm64Tool,
            params = emptyMap(),
            sshConfigured = false,
            arm64BinaryAvailable = false
        )
        assertTrue(adaptedArm64.wasAdapted)
        assertEquals(ExecutionMode.NATIVE_KOTLIN, adaptedArm64.effectiveTool.executionMode)
        assertEquals("tcp_dns_inventory", adaptedArm64.effectiveTool.nativeAction)
    }

    @Test
    fun nativeDirectoryEnumAndDbDiagnosticAndJwtWorkAutonomously() = runBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        val port = server.address.port
        server.createContext("/admin") { exchange ->
            val body = "Admin Panel".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api") { exchange ->
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.createContext("/search") { exchange ->
            val q = exchange.requestURI.rawQuery.orEmpty()
            if (q.contains("afro_diag_type_check")) {
                val err = "PostgreSQL ERROR: invalid input syntax for type integer: afro_diag_type_check".toByteArray()
                exchange.sendResponseHeaders(500, err.size.toLong())
                exchange.responseBody.use { it.write(err) }
            } else {
                val ok = "OK".toByteArray()
                exchange.sendResponseHeaders(200, ok.size.toLong())
                exchange.responseBody.use { it.write(ok) }
            }
        }
        server.start()

        try {
            val executor = NativeDiagnosticExecutor()

            // 1. Directory enum against embedded wordlist
            val dirTool = ToolDefinition(
                id = "test_dir",
                name = "Test Dir",
                category = ToolCategory.WEB_API,
                description = "Test",
                executionMode = ExecutionMode.NATIVE_KOTLIN,
                nativeAction = "web_dir_enum",
                commandTemplate = "noop",
                outputFormat = OutputFormat.JSON,
                requiresScopeAuthorization = false
            )
            val dirRes = executor.execute(
                tool = dirTool,
                validatedParams = mapOf("url" to "http://127.0.0.1:$port", "timeout_ms" to "2000"),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, dirRes.status)
            val dirReport = ToolReportParser.parse(dirTool, dirRes.rawOutput, dirRes.status)
            assertTrue(dirReport.findings.any { it.title.contains("HTTP 200 — /admin") })
            assertTrue(dirReport.findings.any { it.title.contains("HTTP 401 — /api") })

            // 2. DB error-handling diagnostic
            val dbTool = dirTool.copy(
                id = "test_db_diag",
                category = ToolCategory.BASE_DE_DONNEES,
                nativeAction = "web_db_diagnostic"
            )
            val dbRes = executor.execute(
                tool = dbTool,
                validatedParams = mapOf(
                    "url" to "http://127.0.0.1:$port/search",
                    "param_name" to "id",
                    "timeout_ms" to "2000"
                ),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            assertEquals(ToolRunStatus.COMPLETED, dbRes.status)
            val dbReport = ToolReportParser.parse(dbTool, dbRes.rawOutput, dbRes.status)
            assertTrue(dbReport.findings.any { it.severity == FindingSeverity.CRITICAL && it.title.contains("PostgreSQL") })

            // 3. JWT inspection (alg:none)
            val headerB64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"none","typ":"JWT"}""".toByteArray())
            val payloadB64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"sub":"admin","iss":"afrowebserv"}""".toByteArray())
            val jwtFinding = NativeWebAndDbAuditEngines.inspectJwtToken("$headerB64.$payloadB64.", "Test")
            assertEquals(FindingSeverity.CRITICAL, jwtFinding.severity)
        } finally {
            server.stop(0)
        }
    }
}
