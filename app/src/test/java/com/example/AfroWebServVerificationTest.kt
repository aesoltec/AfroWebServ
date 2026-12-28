package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.HotspotPackage
import com.example.data.PortalConfig
import com.example.network.MikroTikSetupEngine
import com.example.network.RouterDiagnostic
import com.example.network.SetupConfig
import com.example.portal.HotspotPortalGenerator
import com.example.server.HttpWebServer
import com.example.server.SiteArchiveManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AfroWebServVerificationTest {

    @Test
    fun realPortalTreeAndZipPreserveSubfoldersBinariesAndChap() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val base = HotspotPortalGenerator.loadRealPortalAssets(ctx.assets)
        assertTrue("Expected real portail-hotspot assets to be bundled", base.size >= 20)
        assertTrue(base.containsKey("login.html"))
        assertTrue(base.containsKey("status.html"))
        assertTrue(base.containsKey("logout.html"))
        assertTrue(base.containsKey("error.html"))
        assertTrue(base.containsKey("alogin.html"))
        assertTrue(base.containsKey("md5.js"))
        assertTrue(base.containsKey("portal.js"))
        assertTrue(base.containsKey("css/style.css"))
        assertTrue(base.containsKey("img/user.svg"))
        assertTrue(base.containsKey("img/password.svg"))
        assertTrue(base.containsKey("xml/WISPAccessGatewayParam.xsd"))
        assertTrue(base.containsKey("favicon.ico"))

        val cfg = PortalConfig(
            hotspotName = "ZONE-TEST",
            slogan = "Wi-Fi rapide",
            ownerName = "AESOLTEC",
            phone = "+22600000000",
            dnsName = "zone.wifi",
            currency = "FCFA",
            packages = listOf(HotspotPackage("p24h", "Pass 24h", "24h", "300 FCFA")),
        )
        val tree = HotspotPortalGenerator.buildRealPortalTree(base, cfg, routerIp = "10.10.10.1")

        // Verify RouterOS CHAP placeholder preserved in login.html
        val loginHtml = tree["login.html"]!!.toString(Charsets.UTF_8)
        assertTrue(loginHtml.contains("$(chap-id)"))
        assertTrue(loginHtml.contains("portail-config.js"))

        // Verify generated config.json / config.js contain offers and no passwords
        val configJsonText = tree["config.json"]!!.toString(Charsets.UTF_8)
        assertTrue(configJsonText.contains("ZONE-TEST"))
        assertTrue(configJsonText.contains("Pass 24h"))
        assertFalse(configJsonText.lowercase().contains("\"password\""))
        assertFalse(configJsonText.lowercase().contains("motdepasse"))

        // Verify ZIP preserves subfolders and favicon.ico binary bytes identically
        val zipBytes = HotspotPortalGenerator.buildZipBytesFromTree(tree, "aes-hotspot")
        val extracted = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                extracted[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        assertTrue(extracted.containsKey("aes-hotspot/css/style.css"))
        assertTrue(extracted.containsKey("aes-hotspot/img/user.svg"))
        assertTrue(extracted.containsKey("aes-hotspot/xml/WISPAccessGatewayParam.xsd"))
        assertTrue(extracted.containsKey("aes-hotspot/portail-config.js"))
        assertArrayEquals(base["favicon.ico"], extracted["aes-hotspot/favicon.ico"])

        // Verify preview neutralizes RouterOS tags without touching source tree
        val preview = HotspotPortalGenerator.buildRealPortalPreviewHtml(tree, "login")
        assertFalse(preview.contains("$(if chap-id)"))
        assertTrue(preview.contains("<style>"))
        assertTrue(tree["login.html"]!!.toString(Charsets.UTF_8).contains("$(if chap-id)"))
    }

    @Test
    fun mergeRealProfilesPreservesExistingPricesAndAddsRealOnes() {
        val existing = listOf(HotspotPackage("1h", "1h", "1 Heure", "100 FCFA"))
        val merged = HotspotPortalGenerator.mergeRealProfiles(existing, listOf("1h", "24h-pro"), "FCFA")
        assertEquals(2, merged.size)
        assertEquals("100 FCFA", merged[0].price)
        assertEquals("24h-pro", merged[1].label)
    }

    @Test
    fun siteArchiveManagerBlocksZipSlip() {
        val tempRoot = Files.createTempDirectory("afro_zipslip_").toFile()
        try {
            val badZip = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zip ->
                    zip.putNextEntry(ZipEntry("../evil.txt"))
                    zip.write("boom".toByteArray())
                    zip.closeEntry()
                }
            }.toByteArray()

            var failed = false
            runCatching {
                SiteArchiveManager.unzipSafe(ByteArrayInputStream(badZip), File(tempRoot, "dest"))
            }.onFailure { failed = true }
            assertTrue("Zip-Slip traversal must be rejected", failed)
            assertFalse(File(tempRoot, "evil.txt").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun siteArchiveManagerPreservesSiblingInstancesAndBinaryRoundTrip() {
        val sitesRoot = Files.createTempDirectory("afro_sites_").toFile()
        try {
            val existing = File(sitesRoot, "MIKHMON-AIO").apply { mkdirs() }
            File(existing, "admin.php").writeText("<?php echo 'real'; ?>")
            File(existing, "include").mkdirs()
            File(existing, "include/config.php").writeText("<?php \$data['mikhmon'] = array('1'=>'mikhmon>|>aWNlbA=='); ?>")

            // Verify real Mikhmon detection & default password 1234 detection
            val info = SiteArchiveManager.inspectInstance(existing)
            assertTrue(info.isMikhmon)
            assertTrue(info.isValid)
            assertTrue(info.hasDefaultMikhmonPassword)

            // Verify changed password is not flagged as default
            val safeMikhmon = File(sitesRoot, "mikhmon-v3").apply { mkdirs() }
            File(safeMikhmon, "admin.php").writeText("<?php ?>")
            File(safeMikhmon, "include").mkdirs()
            File(safeMikhmon, "include/config.php").writeText("<?php \$data['mikhmon'] = array('1'=>'mikhmon>|>Y2hhbmdlZA=='); ?>")
            assertFalse(SiteArchiveManager.hasDefaultMikhmonPassword(safeMikhmon))

            // Verify empty folder is faithfully reported invalid
            val emptyDir = File(sitesRoot, "broken-site").apply { mkdirs() }
            assertFalse(SiteArchiveManager.inspectInstance(emptyDir).isValid)

            // Build ZIP containing subfolder + binary file and import as new site
            val binPayload = byteArrayOf(0x00, 0x01, 0x7F, 0x55, 0x0A, 0xFF.toByte())
            val zipBytes = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { z ->
                    z.putNextEntry(ZipEntry("custom/index.html"))
                    z.write("<h1>OK</h1>".toByteArray())
                    z.closeEntry()
                    z.putNextEntry(ZipEntry("custom/img/logo.bin"))
                    z.write(binPayload)
                    z.closeEntry()
                }
            }.toByteArray()

            val workDir = Files.createTempDirectory("afro_work_").toFile()
            val importRes = SiteArchiveManager.importZipSite(
                source = ByteArrayInputStream(zipBytes),
                sitesRoot = sitesRoot,
                workDir = workDir,
                fallbackName = "custom",
            )
            assertTrue(importRes.importedNames.contains("custom"))
            assertTrue("Existing MIKHMON-AIO must be untouched", File(existing, "admin.php").exists())
            assertArrayEquals(binPayload, File(sitesRoot, "custom/img/logo.bin").readBytes())

            // Export back to ZIP and verify subfolder + binary bytes preserved
            val outBos = ByteArrayOutputStream()
            SiteArchiveManager.exportFolderToZip(File(sitesRoot, "custom"), outBos, wrapInRootName = true)
            val reRead = linkedMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(outBos.toByteArray())).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    reRead[e.name] = zis.readBytes()
                    zis.closeEntry()
                }
            }
            assertArrayEquals(binPayload, reRead["custom/img/logo.bin"])
        } finally {
            sitesRoot.deleteRecursively()
        }
    }

    @Test
    fun deviceModeBlockerExplicitlyRefusesBlockedCapabilities() {
        val blockedBoth = RouterDiagnostic(
            deviceModeSummary = "home",
            schedulerAllowed = false,
            hotspotAllowed = false,
        )
        val msgBoth = blockedBoth.deviceModeBlockerMessage(requiresHotspot = true)
        assertNotNull(msgBoth)
        assertTrue(msgBoth!!.contains("Planificateur"))
        assertTrue(msgBoth.contains("Hotspot"))

        val blockedSchedulerOnly = RouterDiagnostic(
            deviceModeSummary = "home",
            schedulerAllowed = false,
            hotspotAllowed = true,
        )
        assertNotNull(blockedSchedulerOnly.deviceModeBlockerMessage(requiresHotspot = false))

        val allowed = RouterDiagnostic(
            deviceModeSummary = "advanced",
            schedulerAllowed = true,
            hotspotAllowed = true,
        )
        assertNull(allowed.deviceModeBlockerMessage(requiresHotspot = true))
    }

    @Test
    fun setupEngineTracksFailuresAndNeverLogsUnconditionalSuccess() {
        val cfg = SetupConfig(enableHotspot = true, enablePppoe = false)
        val script = MikroTikSetupEngine.generateScript(cfg, isRouterOs7 = true)
        assertTrue(script.contains(":global afroFailed false"))
        assertTrue(script.contains(":set afroFailed true"))
        assertTrue(script.contains(":if (\$afroFailed)"))
        assertTrue(script.contains("AfroSetup terminé avec erreurs"))
    }

    @Test
    fun httpServerBlocksRawPhpDownloadAndServesStaticFiles() = runBlocking {
        val sitesRoot = Files.createTempDirectory("afro_http_").toFile()
        val siteDir = File(sitesRoot, "MIKHMON-AIO").apply { mkdirs() }
        File(siteDir, "admin.php").writeText("<?php secret_password(); ?>")
        File(siteDir, "ok.html").writeText("<html><body>HELLO</body></html>")

        val port = 18923
        val server = HttpWebServer(sitesRoot)
        try {
            server.start(port = port, bindLan = false, activeSite = "MIKHMON-AIO")
            delay(250L)

            val okConn = (URL("http://127.0.0.1:$port/ok.html").openConnection() as HttpURLConnection)
            assertEquals(200, okConn.responseCode)
            assertTrue(okConn.inputStream.bufferedReader().readText().contains("HELLO"))
            okConn.disconnect()

            val phpConn = (URL("http://127.0.0.1:$port/admin.php").openConnection() as HttpURLConnection)
            assertEquals("Raw PHP must NOT be downloadable", 501, phpConn.responseCode)
            val errBody = phpConn.errorStream?.bufferedReader()?.readText().orEmpty()
            assertFalse("PHP source must never leak", errBody.contains("secret_password"))
            phpConn.disconnect()
        } finally {
            server.stop()
            sitesRoot.deleteRecursively()
        }
    }
}
