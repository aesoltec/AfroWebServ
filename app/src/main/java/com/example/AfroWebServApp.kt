package com.example

import android.app.Application
import com.example.data.AfroDatabase
import com.example.data.AppRepository
import com.example.data.PreferencesStore
import com.example.portal.HotspotPortalGenerator
import com.example.server.HttpWebServer
import com.example.server.PhpRuntimeManager
import java.io.File

class AfroWebServApp : Application() {
    lateinit var repository: AppRepository
        private set

    lateinit var webServer: HttpWebServer
        private set

    lateinit var phpRuntime: PhpRuntimeManager
        private set

    lateinit var webSitesRoot: File
        private set

    lateinit var legacyMikhmonRoot: File
        private set

    override fun onCreate() {
        super.onCreate()
        val db = AfroDatabase.get(this)
        val prefs = PreferencesStore(this)
        repository = AppRepository(db.routerDao(), db.antennaDao(), prefs)

        webSitesRoot = File(filesDir, "www").apply { mkdirs() }
        legacyMikhmonRoot = File(filesDir, "htdocs")
        webServer = HttpWebServer(
            sitesRoot = webSitesRoot,
            extraRoots = mapOf("htdocs" to legacyMikhmonRoot),
        )
        phpRuntime = PhpRuntimeManager(this)

        // Déploie le vrai portail captif /afroClaude/assets/portail-hotspot au premier lancement
        // sans écraser les modifications existantes de l'utilisateur.
        val portalDir = File(webSitesRoot, "portail-hotspot")
        if (!portalDir.exists() || !File(portalDir, "portal.js").exists()) {
            HotspotPortalGenerator.writeRealPortalToDir(
                assets = assets,
                cfg = com.example.data.PortalConfig(),
                dir = portalDir,
            )
        }
        val demoSite = File(webSitesRoot, "accueil-aesoltec")
        if (!demoSite.exists()) {
            demoSite.mkdirs()
            File(demoSite, "index.html").writeText(
                HotspotPortalGenerator.defaultWelcomeHtml(),
                Charsets.UTF_8
            )
        }
    }
}
