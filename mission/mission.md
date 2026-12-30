# Mission Technique & Roadmap — AfroWebServ

> **Organisation des rôles**
> - **Rôle Analyste / Architecte** : réalise l’audit du dépôt, identifie les anomalies/risques, rédige les spécifications de correction et propose les axes d’innovation dans ce document.
> - **Rôle LLM Codeur** : implémente les corrections et innovations ci-dessous de manière incrémentale, vérifie la compilation (`./gradlew assembleDebug` / tests unitaires) après chaque lot, et **documente obligatoirement chaque intervention dans la section « Journal des modifications » en bas de ce fichier**.

---

## Règles impératives pour le LLM Codeur

1. **Périmètre technique** : Kotlin exclusivement, Jetpack Compose (Material 3), Gradle Kotlin DSL (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`).
2. **Interdictions** :
   - Ne jamais modifier `debug.keystore`, `debug.keystore.base64`, ni les blocs `signingConfigs` / `signingConfig` dans `app/build.gradle.kts`.
   - Ne jamais créer ni utiliser de fichier `local.properties`.
   - Ne pas ajouter de `productFlavors` ni modifier le chemin de sortie de l’APK debug (`app/build/outputs/apk/debug/app-debug.apk`).
   - Ne jamais casser la compatibilité du format coffre-fort `.aws` (`VaultCrypto.kt`, en-tête `AWS1`) ni des instances Mikhmon existantes dans `filesDir/htdocs`.
3. **Traçabilité obligatoire** :
   - À chaque tâche traitée, mettre à jour son statut dans le tableau de suivi (`[ ]` → `[x]`) et ajouter une entrée structurée dans le **Journal des modifications** (section 7) précisant : date, ID de tâche, fichiers modifiés, résumé des changements, et résultat de compilation/tests.

---

## Lot 1 — Corrections Critiques (Fiabilité & Cycle de vie Android)

### `CORR-01` — Filtrer les sites sans IP dans Watchdog et AutoBackup
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/routeros/RouterWatchdogService.kt` (l.165-174)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/routeros/BackupScheduler.kt` (l.384-409)
- **Problème** : `MikhmonRepository.DEFAULT_SITES` contient 4 profils modèles (`MIKHMON-AIO`, `mikhmon-v3`, `mikhmon-v7112`, `mikhmon-v7135`) avec `ip = ""`. Les deux services tentent de se connecter à `"":8728` et déclenchent en boucle des alertes/logs `"Routeur injoignable (:8728)"`.
- **Correction attendue** :
  - Filtrer `sites.filter { it.ip.isNotBlank() }` avant la boucle dans `runSweepOnce()` et `runBackupSweep()`.
  - Si aucun site n’a d’IP configurée, ne pas émettre d’alerte `CRITICAL` répétée ; journaliser uniquement un statut `SKIP` informatif (ou silencieux dans le watchdog).

### `CORR-02` — Migrer les sauvegardes planifiées vers WorkManager & sécuriser les Foreground Services
- **Fichiers concernés** :
  - `app/src/main/AndroidManifest.xml` (l.25-47)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/routeros/BackupScheduler.kt` (l.150-190, 306-358)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/routeros/RouterWatchdogService.kt` (l.121-156)
  - `gradle/libs.versions.toml` & `app/build.gradle.kts` (ajout de `androidx.work:work-runtime-ktx`)
- **Problème** :
  - Avec `targetSdk = 36`, Android 15+ impose un quota maximal de **6 h / 24 h** aux services `foregroundServiceType="dataSync"` avant arrêt forcé.
  - `BackupSchedulerReceiver` lance `AutoBackupService` via `startForegroundService()` depuis `BOOT_COMPLETED` / `AlarmManager`, ce qui provoque un crash `ForegroundServiceStartNotAllowedException` sur Android 12+.
  - `AutoBackupService` (l.352) et `RouterWatchdogService` (l.145) appellent `startForeground(id, notif)` sans passer le `foregroundServiceType` explicite à 3 arguments sur API 29+.
- **Correction attendue** :
  - Remplacer `AlarmManager + AutoBackupService` par un `CoroutineWorker` **WorkManager** (`PeriodicWorkRequest` avec `Constraints(requiredNetworkType = NetworkType.UNMETERED)` quand `wifiOnly = true`).
  - Encadrer tout `startForegroundService(...)` restant avec `try { ... } catch (e: ForegroundServiceStartNotAllowedException)` et passer `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC` (ou un type plus adapté selon le besoin réel) dans `startForeground` sur Android Q+.

### `CORR-03` — Corriger le cycle de vie du verrouillage applicatif (`AppLock`)
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/MainActivity.kt` (l.309-328)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/security/AppLockManager.kt` (l.32-72)
  - `app/src/main/java/com/aesoltec/afrowebserv/ui/security/AppLockScreen.kt` (l.113-127)
- **Problème** :
  - `unlocked` n’est évalué qu’à la création de la composition : mettre l’application en arrière-plan puis revenir ne reverrouille jamais l’accès.
  - `LocalMikhmonServer.start()` et `LocalServerService.startService()` démarrent dans `onCreate()` avant même que le PIN/biométrie soit validé.
  - `AppLockManager.hashPin()` n’effectue qu’un seul `SHA-256` sans itérations ni protection contre la force brute.
- **Correction attendue** :
  - Observer le cycle de vie (`DisposableEffect` + `Lifecycle.Event.ON_STOP` / `ON_START` ou `ProcessLifecycleOwner`) pour reverrouiller l’UI dès que l’app passe en arrière-plan (avec délai de grâce optionnel court ex. 5-15 s pour éviter de bloquer lors d’un `CreateDocument`/`OpenDocument` système).
  - Ne démarrer le serveur local depuis l’UI qu’une fois `unlocked == true` (sauf service déjà explicitement démarré par l’utilisateur).
  - Remplacer `SHA-256` simple par `PBKDF2WithHmacSHA256` (120 000+ itérations, migration transparente des anciens hash au premier déverrouillage réussi) et ajouter un délai exponentiel / verrouillage temporaire (ex. 30 s après 5 tentatives erronées).

### `CORR-04` — Supprimer le double démarrage du serveur & les `Thread.sleep` en coroutine
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/MainActivity.kt` (l.309-312)
  - `app/src/main/java/com/aesoltec/afrowebserv/ui/home/DashboardViewModel.kt` (l.91-94)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/server/LocalMikhmonServer.kt` (l.295, 453, 488)
- **Problème** : Double appel à `start()`/`startService()` au démarrage ; utilisation de `Thread.sleep(100)` et `Thread.sleep(1000)` dans `scope.launch` (blocage du thread de coroutine) ; arrêt du processus PHP sans `destroyForcibly()`.
- **Correction attendue** :
  - Centraliser le démarrage initial dans un seul point d’entrée.
  - Remplacer `Thread.sleep` par `kotlinx.coroutines.delay` (`startInternal` doit être `suspend fun` ou s’exécuter sur un dispatcher dédié proprement annulable).
  - Dans `stopLocked()`, appeler `proc.destroy()`, attendre brièvement ou appeler `proc.destroyForcibly()` si `proc.isAlive`.

### `CORR-05` — Corriger le repli `GET` sur `probeHttp()`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/network/NetworkToolboxEngine.kt` (l.655-700)
- **Problème** : En cas de réponse `405`/`501` à `HEAD`, la requête `GET` de repli ouvre une nouvelle `HttpURLConnection` sans réappliquer la configuration TLS utilisée pour `HEAD`.
- **Correction attendue** : Factoriser la création et la configuration de `HttpURLConnection` dans une fonction helper unique utilisée pour `HEAD` et `GET`.

---

## Lot 2 — Durcissement Sécurité & Confidentialité

### `SEC-01` — Chiffrer les mots de passe routeurs dans `MikhmonRepository`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/mikhmon/MikhmonRepository.kt` (l.25, 56-107)
- **Problème** : Les identifiants API des routeurs (`sites_json`, champ `pass`) sont sauvegardés en clair dans `SharedPreferences`.
- **Correction attendue** :
  - Créer un helper de chiffrement basé sur **Android Keystore** (`KeyGenParameterSpec` AES-256-GCM, sans dépendance dépréciée) pour chiffrer les mots de passe (ou tout le payload `sites_json`) avant stockage dans `SharedPreferences`.
  - Migrer automatiquement les entrées en clair existantes lors de la première lecture.

### `SEC-02` — Ajouter le support `api-ssl` (TLS port 8729) dans `RouterOsApiClient` et corriger `wizard.php`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/routeros/RouterOsApiClient.kt` (l.200-252)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/mikhmon/MikhmonRepository.kt` (`MikhmonSite`)
  - `app/src/main/assets/wizard.php` (l.78)
- **Problème** : `RouterOsApiClient` n’établit que des connexions TCP en clair (`8728`) et envoie `=password=$pass` en clair dans le premier paquet. De plus, `wizard.php` désactive `api-ssl` lorsque `secure` est coché.
- **Correction attendue** :
  - Ajouter `useTls: Boolean = false` (ou détection automatique sur port `8729`) dans `MikhmonSite` et `RouterOsApiClient` via `SSLSocketFactory`, avec gestion TOFU (mémorisation d’empreinte SHA-256 du certificat du routeur par IP/port avec alerte si l’empreinte change).
  - Mettre à jour `wizard.php` ligne 78 pour ne pas désactiver `api-ssl` (et optionnellement restreindre `api` au LAN tout en conservant `api-ssl`).

### `SEC-03` — Restreindre le bridge JS `window.Afro` et échapper le HTML dans `WebFigScreen`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/ui/browser/WebFigScreen.kt` (l.388-414, 478-516)
- **Problème** :
  - `addJavascriptInterface(..., "Afro")` reste actif sur toute page web visitée dans la WebView (même des sites externes saisis dans la barre d’URL), exposant `Afro.networks()` et `Afro.save()`.
  - `reqUrl` et `baseHost` sont insérés sans échappement dans `errorHtml`.
- **Correction attendue** :
  - N’attacher `addJavascriptInterface(..., "Afro")` que lorsque l’URL cible initiale est locale (`127.0.0.1` / `localhost`), et bloquer/détacher ou refuser l’exécution côté interface si `webView.url` n’appartient pas à `http://127.0.0.1:*` ou `http://localhost:*`.
  - Échapper `reqUrl` et `baseHost` dans `errorHtml` avec `android.text.TextUtils.htmlEncode(...)`.

### `SEC-04` — Scoper la tolérance TLS aux équipements locaux/diagnostics explicites
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/network/NetworkToolboxEngine.kt` (l.665-675)
  - `app/src/main/java/com/aesoltec/afrowebserv/data/network/AntennaEngine.kt` (l.247-255)
- **Problème** : `probeHttp()` contourne la validation de certificat et de nom d’hôte pour toutes les URL HTTPS, même sur Internet public.
- **Correction attendue** :
  - Ne tolérer les certificats auto-signés que pour les adresses IP privées/locales (`isSiteLocalAddress` / `isLoopbackAddress` / `100.64.0.0/10`) ou lorsque l’utilisateur active explicitement une option de diagnostic « Ignorer erreurs TLS » dans l’UI, et retourner un indicateur `tlsVerified: Boolean` dans le rapport `HttpProbeReport`.

### `SEC-05` — Sécuriser l’exposition LAN et le filtrage des fichiers dans `LocalMikhmonServer`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/server/LocalMikhmonServer.kt` (l.199, 731-751, 1860-1898)
- **Problème** : Lorsque `exposeOnLan = true` (`0.0.0.0`), le serveur Kotlin de repli sert `/api/routers`, `/routers.php`, `/htdocs.zip`, et des dotfiles/fichiers non-`.php` de `htdocs/` sans authentification à tout appareil du Wi-Fi local.
- **Correction attendue** :
  - Interdire dans `serveHtdocsStatic` l’accès aux fichiers cachés (`.installed`, `.removed`, `.htaccess`), `.bak`, `.log`, `.zip`, `.db` et au dossier `include/`.
  - Interdire dans `serveBundledAsset` le téléchargement de `htdocs.zip`, `*.php`, `PHP_LICENSE.txt`.
  - Lorsque la requête provient d’une IP non-loopback (`clientIp != "127.0.0.1"` et `!= "::1"`), exiger une session authentifiée ou un jeton d’accès LAN affiché dans l’application avant d’accéder aux endpoints sensibles (`/api/routers`, `/afrobox.php`, `/wizard.php`, `/scanner.php`).

### `SEC-06` — Empêcher l’injection d’options dans `/system/bin/ping`
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/data/network/PingHeatmapEngine.kt` (l.348-355)
  - Vérifier également `ScannerEngine.kt`, `SpeedTestEngine.kt`, `NetworkDiagEngine.kt`, `MultiWanMonitorEngine.kt`.
- **Problème** : La regex `^[A-Za-z0-9.\-:]+$` autorise un `-` en premier caractère, permettant de passer des flags CLI à `/system/bin/ping`.
- **Correction attendue** : Créer une fonction utilitaire partagée `NetsUtil.isSafeHostOrIp(host: String): Boolean` qui rejette tout hôte vide, commençant par `-`, ou ne respectant pas le format IPv4 / IPv6 / hostname RFC 1123 valide.

### `SEC-07` — Remplacer `usesCleartextTraffic="true"` global par `network_security_config.xml`
- **Fichiers concernés** :
  - `app/src/main/AndroidManifest.xml` (l.21)
  - Nouveau fichier : `app/src/main/res/xml/network_security_config.xml`
- **Problème** : `android:usesCleartextTraffic="true"` autorise le HTTP non chiffré vers tout domaine public.
- **Correction attendue** :
  - Définir `cleartextTrafficPermitted="false"` par défaut pour les domaines publics, tout en autorisant le trafic en clair pour `127.0.0.1` / `localhost` et les IP privées locales nécessaires à l’administration de routeurs/antennes hors HTTPS. *(Note : vérifier sous Android que les IP LAN arbitraires restent accessibles via WebView/HttpURLConnection selon la politique `base-config` vs `domain-config`, ou documenter la plage autorisée.)*

---

## Lot 3 — Conformité Google Play, Binaires Natifs & Build Release

### `PLAY-01` — Supprimer la permission sensible `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- **Fichiers concernés** :
  - `app/src/main/AndroidManifest.xml` (l.9)
  - `app/src/main/java/com/aesoltec/afrowebserv/MainActivity.kt` (l.331-355)
- **Problème** : Cette permission est fortement restreinte sur Google Play et cause des refus automatisés.
- **Correction attendue** : Retirer `<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />` du Manifeste et ouvrir `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` avec explication utilisateur dans une boîte de dialogue.

### `PLAY-02` — Supprimer les binaires natifs inutilisés (`libmactelnet.so`) & auditer `libphp.so`
- **Fichiers concernés** :
  - `app/src/main/jniLibs/arm64-v8a/libmactelnet.so` (2,16 Mo)
  - `app/src/main/jniLibs/armeabi-v7a/libmactelnet.so` (2,23 Mo)
  - `app/src/main/jniLibs/*/libphp.so`
- **Problème** : `libmactelnet.so` ajoute ~4,4 Mo à l’APK sans aucun appel dans le code. De plus, `targetSdk = 36` impose un alignement ELF 16 Ko sur `arm64-v8a` pour Google Play (Android 15+).
- **Correction attendue** :
  - Soit supprimer `libmactelnet.so` (et mettre à jour la mention dans `MoreScreens.kt` si nécessaire), soit l’intégrer réellement si prévu.
  - Vérifier l’alignement des segments LOAD de `libphp.so` (`arm64-v8a`) avec `llvm-readelf -l` / `objdump -p` (alignement `0x4000` / 16 Ko) et documenter le résultat dans le journal.

### `PLAY-03` — Activer R8 (`isMinifyEnabled`) et le shrinking sur `buildTypes.release`
- **Fichiers concernés** :
  - `app/build.gradle.kts` (l.35-38)
  - `app/proguard-rules.pro` (à créer si absent)
- **Correction attendue** : Activer `isMinifyEnabled = true` et `isShrinkResources = true` pour `release`, avec règles ProGuard/R8 protégeant les classes `@Serializable`, `JavascriptInterface` (`Afro`) et les `BroadcastReceiver` / `Service` / `AppWidgetProvider`.

### `PLAY-04` — Corriger le port dynamique dans le Widget
- **Fichiers concernés** :
  - `app/src/main/java/com/aesoltec/afrowebserv/widget/AfroWebServWidgetProvider.kt` (l.42-45)
- **Correction attendue** : Afficher `LocalMikhmonServer.status.value.baseUrl` au lieu de coder en dur `"127.0.0.1:8080"`, et déplacer la lecture dépôt hors du thread UI si nécessaire (`goAsync()`).

---

## Lot 4 — Refactorisation, Qualité & Couverture de Tests

### `ARCH-01` — Découper `LocalMikhmonServer.kt` (1 952 lignes)
- Extraire en classes dédiées :
  1. `PhpRuntimeManager` (cycle de vie du processus natif `libphp.so`, parsing des logs, redémarrage).
  2. `EmbeddedHttpServer` (serveur `ServerSocket`, parsing HTTP, routing statique).
  3. `MikhmonFallbackRenderer` (génération des vues HTML/JSON quand PHP natif est absent).

### `ARCH-02` — Supprimer le couplage `activeDashboardVm` dans `MainActivity.kt` (1 003 lignes)
- Extraire la définition des `@Serializable` routes et le `NavHost` dans `ui/navigation/AfroNavGraph.kt`.
- Supprimer `private var activeDashboardVm: DashboardViewModel?` en gérant les actions d’export/import via un gestionnaire d’événements ou des lambdas passées proprement aux écrans.

### `ARCH-03` — Modulariser les écrans et moteurs > 1 000 lignes
- Découper progressivement `HomeScreen.kt` (1 965 l.), `MultiWanScreen.kt` (1 866 l.), `MultiWanEngine.kt` (1 639 l.), `RouterOsWizardEngine.kt` (1 575 l.) et `NetworkToolboxEngine.kt` (1 426 l.) en sous-composants/use-cases cohérents (< 500 lignes par fichier).

### `ARCH-04` — Créer la suite de tests unitaires (`app/src/test/`)
- Ajouter JUnit / `kotlinx-coroutines-test` / Robolectric et couvrir en priorité :
  - `VaultCryptoTest` (chiffrement/déchiffrement `.aws`, mauvais mot de passe, format invalide).
  - `RouterOsProtocolTest` (encodage/décodage des longueurs de mots RouterOS et challenge MD5).
  - `PhpHtdocsInstallerTest` (protection Zip Slip lors de `importSitesZip`, réparation `config.php`).
  - `MikhmonRepositoryTest` (parsing `config.php`, sérialisation/migration chiffrée).
  - `NetsUtilHostValidationTest` (validation IP/hôtes contre injection de flags).

---

## Lot 5 — Propositions d’Innovation (Terrain, WISP & Hotspot)

Les fonctionnalités actuelles couvrent déjà Mikhmon local, l’API RouterOS, le Multi-WAN, le ping heatmap, l’alignement acoustique d’antennes, l’audit de sécurité et l’impression HTML/A4/58mm via `PrintManager`. Les innovations suivantes visent à différencier fortement **AfroWebServ** sur le terrain pour les techniciens installateurs réseaux, intégrateurs MikroTik et équipes WISP (zones à connectivité instable, déploiements multi-sites) :

### `INNOV-01` — Impression directe Bluetooth ESC/POS (58mm / 80mm) + QR Code Auto-Login sur tickets
- **Valeur terrain** : Lors de la mise en service d’un hotspot sur site (hôtel, campus, cyber, Wi-Fi zone), le technicien configure souvent des imprimantes thermiques Bluetooth économiques sans pilote Android `PrintManager` et doit valider l’impression des lots de test. Générer un QR code contenant l’URL de connexion automatique hotspot (`http://<dnsName>/login?username=<code>&password=<code>`) permet aux utilisateurs finaux de se connecter en un scan dès la livraison du site.
- **Pistes techniques** :
  - Enrichir `VoucherPrinter.kt` avec génération de QR code bitmap/SVG (ex. ZXing core) dans les templates HTML existants.
  - Ajouter un module `EscPosBluetoothPrinter` (profil SPP Bluetooth Classic, commandes ESC/POS texte + QR code natif `GS ( k` + coupe papier) avec mémorisation de l’imprimante configurée sur le site.

### `INNOV-02` — Dossier de Réception Chantier (PV Technique PDF + Bundle `.rsc`)
- **Valeur terrain** : À la fin d’une installation ou d’une intervention de maintenance (MikroTik, pont PtP, Multi-WAN), le technicien installateur doit remettre au client ou à sa direction technique un procès-verbal clair prouvant le bon fonctionnement du site : topologie IP/VLAN, identité RouterOS, débits mesurés, latences, score d’audit sécurité et sauvegarde de référence.
- **Pistes techniques** :
  - Agréger en un clic les mesures déjà collectées (`RouterHealthViewModel`, `SpeedTestEngine`, `PingHeatmapEngine`, `RouterSecurityAuditor`, `SubnetVlanEngine`, `AntennaAlignmentEngine`) dans un générateur `SiteHandoverReportGenerator`.
  - Produire un **PV d’intervention imprimable/exportable en PDF** via `PrintManager` (nom du site, nom du technicien, horodatage, synthèse des tests) accompagné d’une archive `.zip` contenant la sauvegarde `.rsc` initiale de livraison.

### `INNOV-03` — Éditeur Visuel de Portail Captif (« No-Code ») pour Déploiement Site
- **Valeur terrain** : Aujourd’hui le wizard génère un portail HTML standard. Permettre au technicien d’adapter rapidement la page `login.html` à l’identité visuelle du site installé (logo importé via Android Photo Picker, couleurs, titre du réseau, message d’accueil, pages `status.html`/`alogin.html` et coordonnées du support technique) évite toute retouche HTML manuelle sur le terrain.
- **Pistes techniques** :
  - Créer un écran `CaptivePortalDesignerScreen` avec prévisualisation live dans `WebView`, compression du logo en Base64/asset léger compatible mémoire flash limitée des MikroTik, génération du ZIP `hotspot/` et déploiement 1-clic via `FtpPortalUploader`.

### `INNOV-04` — Comparateur Visuel de Snapshots (Diff `.rsc`) & Rollback Sécurisé
- **Valeur terrain** : Avant de pousser une règle Multi-WAN, pare-feu ou hotspot en production, le technicien a besoin de savoir exactement ce qui a changé entre deux sauvegardes RouterOS.
- **Pistes techniques** :
  - Étendre `RouterBackupEngine` et `BackupsTerminalScreen` avec un moteur de diff ligne-à-ligne (ajouts en vert, suppressions en rouge) entre deux exports `.rsc` stockés localement.
  - Ajouter un mode **« Safe Mode / Auto-Rollback »** lors de l’application de scripts critiques (activer le Safe Mode API RouterOS ou un `/system scheduler` temporaire de restauration à +3 min annulé automatiquement si le technicien confirme que le routeur reste joignable).

### `INNOV-05` — Assistant de Diagnostic Expert RouterOS 100% Hors-Ligne (Moteur de Corrélation)
- **Valeur terrain** : Sur un pylône ou un site rural sans Internet, un technicien face à une panne doit croiser plusieurs symptômes (CPU à 100%, table ARP saturée, DNS bloqué, saturation d’une Simple Queue, échec PPPoE/RADIUS, MTU PPPoE trop élevé).
- **Pistes techniques** :
  - Construire un moteur de règles déterministes `RouterExpertAdvisor` exploitant les métriques déjà collectées (`RouterOsApiClient`, `SnmpClient`, `NetworkDiagEngine`) pour produire un arbre de causes probables classées par confiance, accompagné de boutons « Appliquer le correctif » prévisualisés.

### `INNOV-06` — Aide au Pointage d’Antennes par Capteurs Téléphone (Compas + Inclinaison + Azimut Cible)
- **Valeur terrain** : `AntennaAlignmentScreen` gère déjà le signal d’antenne et le bip acoustique (`AcousticAlignmentBeeper`), mais lors d’une nouvelle installation sur pylône avant même d’accrocher le lien radio, le technicien doit orienter l’antenne vers les coordonnées GPS du relais distant.
- **Pistes techniques** :
  - Ajouter un calculateur de **liaison PtP (azimut magnétique, angle d’élévation, distance, calcul de zone de Fresnel 60 % en 2,4 / 5 / 60 GHz)** couplé aux capteurs d’orientation (`SensorManager` + `DisplayManager` pour le remappage d’axes) afin d’afficher une boussole visuelle de visée.

### `INNOV-07` — Profils d’Équipements Multi-Marques unifiés (Ubiquiti / Mimosa / Cambium / OpenWrt / MikroTik)
- **Valeur terrain** : `OutilsScreen` se positionne déjà comme « couteau suisse multi-marques ». Aller plus loin que la simple ouverture WebView en ajoutant la lecture SNMP standardisée (MIB Wi-Fi/Interfaces/Uptime/CCQ) pour afficher la santé des stations clientes Ubiquiti/Cambium aux côtés du routeur MikroTik dans un même tableau de bord topologique.
- **Pistes techniques** :
  - Étendre `SnmpClient.kt` avec des profils OID par constructeur et relier les équipements détectés par `AntennaEngine` / `ScannerEngine` à une vue topologique simple (Passerelle WAN → Routeur MikroTik → Pont PtP Antenne → Clients Hotspot).

### `INNOV-08` — Journal Terrain Room & File de Synchronisation Hors-Ligne (Implémenté)
- **Valeur terrain** : Lors des interventions sur site isolé ou sans connectivité WAN, toutes les mesures critiques réalisées par le technicien (alignement antenne RSSI/SNR/CCQ, tests de débit & jitter, traceroutes/scans de ports, audits RouterOS) sont persistées localement dans une base SQLite Room (`FieldLogDatabase`) avec état de synchronisation (`PENDING` / `SYNCED`) pour export par lot JSON ou CSV vers le central technique dès le retour de la connectivité.
- **Pistes techniques d'extension (Propositions suivantes)** :
  - Ajouter un `WorkManager` `FieldTelemetrySyncWorker` optionnel (avec contrainte `NetworkType.CONNECTED`) pour pousser automatiquement les lots `PENDING` vers un webhook HTTPS d'entreprise configuré par le technicien (avec authentification Bearer stockée via `KeystorePrefsCrypto`).
  - Couvrir `FieldMetricDao` et `FieldLogRepository` par des tests Robolectric in-memory Room (`ARCH-05`).

### `INNOV-09` — Oscilloscope Radio & Graphe Signal Canvas Temps Réel (Implémenté)
- **Valeur terrain** : Sur pylône ou toiture, un indicateur numérique instantané ne suffit pas pour détecter les micro-coupures ou l'évanouissement par trajets multiples. Le composant `RealTimeSignalStrengthChart` dessine en Jetpack Compose `Canvas` la courbe RSSI lissée (60 échantillons), les zones de qualité RF, le seuil cible de verrouillage, le marqueur de pic, le jitter RF moyen et la superposition optionnelle des courbes SNR (dB) et CCQ (%).
- **Pistes techniques d'extension (Propositions suivantes)** :
  - Coupler l'oscilloscope avec l'enregistrement automatique de sessions comparatives multi-canaux (2,4 GHz vs 5 GHz vs 60 GHz) dans `FieldLogDatabase`.

### `ARCH-05` — Prochaines améliorations d'architecture & qualité identifiées
- **Tests Robolectric & unitaires manquants** : Ajouter une suite dédiée dans `app/src/test/` pour `FieldMetricDao` (Room in-memory), `RouterExpertAdvisor` (règles de corrélation CPU/DHCP/PPPoE/NAT), `KeystorePrefsCrypto` et `AppLockManager` (PBKDF2 + verrouillage temporaire).
- **Finalisation conformité & taille APK (`PLAY-02` / `PLAY-03`)** : Auditer les segments ELF 16 Ko de `libphp.so` (`arm64-v8a`), statuer sur `libmactelnet.so` (~4,4 Mo inutilisés) et activer R8 (`isMinifyEnabled = true` / `isShrinkResources = true`) sur `release` après validation des règles ProGuard.

---

## Journal des modifications (À remplir par le LLM Codeur)

### Tableau de suivi des tâches

| ID | Catégorie | Statut | Commit / Date | Notes courtes |
|---|---|---|---|---|
| `CORR-01` | Fiabilité | `[x]` Terminé | 2026-12-30 | Sites sans IP filtrés dans `RouterWatchdogService` & `BackupScheduler` |
| `CORR-02` | Fiabilité | `[x]` Terminé | 2026-12-30 | Migration `BackupScheduler` vers `WorkManager` + `FOREGROUND_SERVICE_TYPE_DATA_SYNC` |
| `CORR-03` | Fiabilité/Sécu | `[x]` Terminé | 2026-12-30 | Reverrouillage `ON_STOP`/`ON_START` + `PBKDF2WithHmacSHA256` + cooldown 5 essais |
| `CORR-04` | Fiabilité | `[x]` Terminé | 2026-12-30 | Démarrage serveur unique après unlock + `delay()` + `destroyForcibly()` |
| `CORR-05` | Fiabilité | `[x]` Terminé | 2026-12-30 | Helper `openConfiguredHttpConnection` partagé `HEAD` / fallback `GET` |
| `SEC-01` | Sécurité | `[x]` Terminé | 2026-12-30 | Chiffrement AES-256-GCM Keystore (`KeystorePrefsCrypto`) dans `MikhmonRepository` |
| `SEC-02` | Sécurité | `[x]` Terminé | 2026-12-30 | Support `api-ssl` (TLS + TOFU SHA-256) dans `RouterOsApiClient` + fix `wizard.php` |
| `SEC-03` | Sécurité | `[x]` Terminé | 2026-12-30 | Isolation bridge JS `Afro` aux hôtes locaux + `htmlEncode` dans `WebFigScreen` |
| `SEC-04` | Sécurité | `[x]` Terminé | 2026-12-30 | Tolérance TLS restreinte aux hôtes privés/locaux + indicateur `tlsVerified` |
| `SEC-05` | Sécurité | `[x]` Terminé | 2026-12-30 | Jeton LAN aléatoire & blocage dotfiles/archives dans `LocalMikhmonServer` |
| `SEC-06` | Sécurité | `[x]` Terminé | 2026-12-30 | `NetsUtil.isSafeHostOrIp` appliqué avant `/system/bin/ping` (5 moteurs) |
| `SEC-07` | Sécurité | `[x]` Terminé | 2026-12-30 | `network_security_config.xml` remplace `usesCleartextTraffic="true"` global |
| `PLAY-01` | Google Play | `[x]` Terminé | 2026-12-30 | Retrait `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` du Manifeste & redirection Paramètres |
| `PLAY-02` | Google Play/APK | `[ ]` À faire | — | Nettoyer `libmactelnet.so` + vérifier alignement 16 Ko `libphp.so` |
| `PLAY-03` | Build Release | `[ ]` À faire | — | Activer R8 (`isMinifyEnabled` / `isShrinkResources`) |
| `PLAY-04` | Widget | `[x]` Terminé | 2026-12-30 | URL dynamique `LocalMikhmonServer.status.value.baseUrl` dans `AfroWebServWidgetProvider` |
| `ARCH-01` | Architecture | `[ ]` À faire | — | Découper `LocalMikhmonServer.kt` |
| `ARCH-02` | Architecture | `[ ]` À faire | — | Extraire `AfroNavGraph` & supprimer `activeDashboardVm` |
| `ARCH-03` | Architecture | `[ ]` À faire | — | Modulariser les fichiers > 1 000 lignes |
| `ARCH-04` | Tests | `[ ]` À faire | — | Ajouter suite de tests unitaires `app/src/test/` |
| `ARCH-05` | Architecture/Tests | `[ ]` À faire | — | Worker sync Room HTTPS + tests Robolectric DAO/ExpertAdvisor/Crypto |
| `INNOV-01` | Innovation | `[ ]` À faire | — | Impression Bluetooth ESC/POS + QR Code auto-login |
| `INNOV-02` | Innovation | `[x]` Terminé | 2026-12-30 | Rapport PDF d'audit et dossier de chantier (`MissionPdfReportGenerator` + UI) |
| `INNOV-03` | Innovation | `[ ]` À faire | — | Éditeur visuel de portail captif pour déploiement site |
| `INNOV-04` | Innovation | `[ ]` À faire | — | Diff `.rsc` + Safe Mode / Auto-Rollback |
| `INNOV-05` | Innovation | `[x]` Terminé | 2026-12-30 | Assistant diagnostic expert hors-ligne (`RouterExpertAdvisor` + UI) |
| `INNOV-06` | Innovation | `[ ]` À faire | — | Pointage d’antennes capteurs + calcul Fresnel |
| `INNOV-07` | Innovation | `[ ]` À faire | — | Profils SNMP multi-marques & vue topologique |
| `INNOV-08` | Innovation | `[x]` Terminé | 2026-12-30 | Journal Terrain Room & file de synchro hors-ligne (`FieldLogDatabase` + UI) |
| `INNOV-09` | Innovation | `[x]` Terminé | 2026-12-30 | Oscilloscope RF temps réel Compose `Canvas` (`RealTimeSignalStrengthChart`) |

---

### Historique détaillé des interventions

#### [2026-12-30] — Lot / Tâches : `INNOV-07` (Scanner Wi-Fi Temps Réel & Cartographie DHCP / Rogue DHCP)
- **Fichiers modifiés / créés** :
  - `AndroidManifest.xml` : ajout `CHANGE_WIFI_STATE`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` et `NEARBY_WIFI_DEVICES` (`neverForLocation`) avec demande runtime propre dans Compose.
  - `data/network/DeviceTaxonomy.kt` : taxonomie complète des équipements réseau (`ROGUE_DHCP`, `DHCP_CAPABLE`, `ROUTER_GATEWAY`, `ACCESS_POINT`, `SWITCH`, `SERVER_NAS`, `CAMERA_IOT`, `PRINTER`, `VOIP_PHONE`, `COMPUTER_PC`, `PHONE_TABLET`, `UNKNOWN`) + règles de détection DHCP autorisé (vert), capable de diffuser (orange) et non autorisé/rogue (rouge).
  - `data/network/DhcpRogueDetector.kt` : lecture dynamique du bail DHCP actif (`LinkProperties` / `WifiManager.dhcpInfo`), sonde UDP DHCPDISCOVER best-effort et interrogation native `/ip/dhcp-server/alert/print` & baux RouterOS quand un routeur MikroTik enregistré est joignable.
  - `data/network/WifiRealtimeScanner.kt` : analyseur Wi-Fi temps réel (RSSI dBm, jauge, sparkline 32 mesures, bande 2.4/5/6 GHz, canal, largeur, débit, sécurité WPA3/WPA2/WEP/Ouvert et alerte SSID mixte / Evil-Twin).
  - `data/network/ScannerEngine.kt` & `ui/scanner/ScannerViewModel.kt` : enrichissement des hôtes avec `deviceType`, `dhcpStatus`, `dhcpNote`, `signalDbm`, test multi-ping x4 (`PingTestSummary` : min/moy/max/jitter/pertes), dérogations manuelles technicien (Autoriser DHCP / Marquer Rogue / Auto) et exports CSV/XML enrichis.
  - `ui/scanner/DeviceVisuals.kt`, `ui/scanner/DhcpTopologyMap.kt`, `ui/scanner/WifiRealtimeTab.kt`, `ui/scanner/ScannerScreen.kt` : interface 3 onglets (**Carte DHCP**, **Sous-réseau**, **Wi-Fi Direct**) avec cartographie virtuelle interactive pan/zoom (étoile radiale + grille par type), icônes/couleurs distinctes par équipement, radar pulsant **rouge** pour DHCP rogue/illégal et alerte **orange** pour équipements pouvant diffuser du DHCP.
- **Résumé technique** :
  - Aucune IP figée : la référence DHCP est détectée dynamiquement depuis le lien réseau actif et modifiable manuellement par le technicien.
  - Les restrictions Android (anti-throttle scan Wi-Fi, permissions localisation, restriction bind UDP 68, table ARP) sont gérées proprement avec messages d'information explicites sans données simulées.
- **Vérifications exécutées** :
  - Build Gradle (`compile_applet`) : OK — compilation KSP + Room + Compose réussie, 0 erreur.
- **Points d’attention / Reste à faire** :
  - Poursuivre `PLAY-02`, `PLAY-03` et `ARCH-01..05`.

#### [2026-12-30] — Lot / Tâches : `INNOV-02`, `INNOV-08` (Extension Indicateur Sync Room & Rapport PDF A4)
- **Fichiers modifiés / créés** :
  - `data/mission/MissionPdfReportGenerator.kt` : moteur natif de génération de rapport A4 et d'export PDF/impression via `PrintManager` et HTML vectoriel complet (entête officiel AESOLTEC AFRIQUE, cartouches statistiques, avancement par lot, tableau exhaustif des 26 tâches, audit de code, journal des interventions et visas de signature technicien / direction).
  - `ui/telemetry/RoomSyncStatusIndicator.kt` : composants UI `RoomSyncStatusCard` et `RoomSyncStatusPill` surveillant l'état de synchronisation de la base Room `FieldLogDatabase` (badge connectivité réseau, compteur d'éléments en attente vs synchronisés, barre de progression animée, déclencheur de synchronisation et raccourci journal).
  - `ui/mission/MissionDialogs.kt` : dialogue `ExportMissionPdfDialog` permettant la personnalisation du nom de l'opérateur, le lancement de l'impression PDF système Android, le partage direct et l'export HTML brut.
  - `ui/mission/MissionScreen.kt` : intégration du déclencheur PDF dans la barre d'action supérieure (`Icons.Default.PictureAsPdf`) et sur le bandeau d'avancement.
  - `ui/home/HomeScreen.kt` & `MainActivity.kt` : carte d'état de synchronisation hors-ligne Room intégrée sur le tableau de bord d'accueil avec redirection interactive vers `FieldLogRoute`.
  - `ui/telemetry/FieldLogScreen.kt` : ajout de la pilule d'état de synchronisation en temps réel `RoomSyncStatusPill` dans la TopAppBar.
- **Résumé technique** :
  - Utilisation du `PrintManager` d'Android sans dépendance tierce lourde pour garantir la compatibilité universelle A4 / impression PDF.
  - Surveillance réactive Flow de `FieldLogRepository.observePendingCount()` et `observeMetricsCount()` pour un retour visuel temps réel de la persistance hors-ligne.
- **Vérifications exécutées** :
  - Build Gradle (`compile_applet` & `./gradlew :app:testDebugUnitTest`) : OK — compilation KSP + Room + Compose réussie, 0 erreur.
- **Points d’attention / Reste à faire** :
  - Poursuivre le traitement des tâches restantes de la feuille de route (`PLAY-02`, `PLAY-03`, `ARCH-01..05`).

#### [2026-12-30] — Lot / Tâches : `CORR-01..05`, `SEC-01..07`, `PLAY-01`, `PLAY-04`, `INNOV-05`, `INNOV-08`, `INNOV-09`
- **Fichiers modifiés / créés** :
  - `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts` : ajout `work-runtime-ktx`, `ksp` (`2.1.0-1.0.29`) et `androidx.room` (`2.7.0`).
  - `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml` : suppression `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `AutoBackupService`, `BackupSchedulerReceiver` ; ajout `networkSecurityConfig`.
  - `data/routeros/BackupScheduler.kt`, `RouterWatchdogService.kt`, `data/server/LocalServerService.kt`, `LocalMikhmonServer.kt`, `widget/AfroWebServWidgetProvider.kt` : migration WorkManager, filtrage IP non vides, `delay()` non bloquant, `destroyForcibly()`, port dynamique widget, jeton LAN + filtrage fichiers statiques.
  - `data/security/KeystorePrefsCrypto.kt`, `AppLockManager.kt`, `ui/security/AppLockScreen.kt`, `data/mikhmon/MikhmonRepository.kt`, `data/routeros/RouterOsApiClient.kt`, `assets/wizard.php`, `ui/home/HomeScreen.kt`, `DashboardViewModel.kt`, `MainActivity.kt` : chiffrement AES-256-GCM Keystore des sites, PBKDF2 + cooldown PIN, reverrouillage en arrière-plan, TLS `api-ssl` avec épinglage TOFU SHA-256.
  - `data/network/NetsUtil.kt`, `PingHeatmapEngine.kt`, `ScannerEngine.kt`, `SpeedTestEngine.kt`, `NetworkDiagEngine.kt`, `MultiWanMonitorEngine.kt`, `NetworkToolboxEngine.kt`, `AntennaEngine.kt`, `ui/browser/WebFigScreen.kt`, `ui/server/ServerManagerScreen.kt` : validation stricte des hôtes `ping`, TLS scopé LAN/privé, isolation `JavascriptInterface("Afro")` et `htmlEncode`.
  - `data/telemetry/FieldMetricEntity.kt`, `FieldMetricDao.kt`, `FieldLogDatabase.kt`, `FieldLogRepository.kt`, `ui/telemetry/FieldLogViewModel.kt`, `FieldLogScreen.kt` : base Room hors-ligne enregistrant mesures RF, débits, diagnostics IP et audits RouterOS avec export batch JSON/CSV.
  - `ui/antennes/AntennaSignalChart.kt`, `AntennaAlignmentScreen.kt`, `AntennesScreen.kt`, `ui/network/SpeedTestScreen.kt`, `NetworkDiagnosticsScreen.kt` : oscilloscope RF temps réel en Compose `Canvas` (60 échantillons, seuils, pic, jitter, SNR/CCQ) et journalisation automatique Room.
  - `data/routeros/RouterExpertAdvisor.kt`, `ui/noc/RouterExpertAdvisorScreen.kt`, `ui/outils/OutilsScreen.kt` : moteur expert RouterOS hors-ligne à corrélation de règles + prévisualisation/application CLI sécurisée.
- **Résumé technique** :
  - Durcissement complet de la fiabilité et sécurité critique sans casser les profils existants (migration transparente des hash PIN et des `sites_json` en clair au premier accès).
  - Ajout d'une télémétrie terrain persistante Room prête pour synchronisation différée et d'un graphe RF temps réel dédié aux techniciens installateurs sur le terrain.
- **Vérifications exécutées** :
  - Build Gradle (`compile_applet` / `./gradlew assembleDebug`) : OK — compilation KSP + Room + Jetpack Compose réussie.
- **Points d’attention / Reste à faire** :
  - Traiter `PLAY-02` (`libmactelnet.so` / alignement 16 Ko `libphp.so`), `PLAY-03` (R8 release) et `ARCH-05` (tests Robolectric + worker de synchro HTTPS optionnel).

> **Instructions pour le LLM Codeur** : Copiez le modèle ci-dessous à chaque lot ou modification effectuée. Ne supprimez jamais les entrées précédentes.

```markdown
#### [AAAA-MM-JJ] — Lot / Tâche(s) : `<IDs>`
- **Fichiers modifiés / créés / supprimés** :
  - `chemin/du/fichier.kt` : description précise de la modification.
- **Résumé technique** :
  - Explication des choix d’implémentation et éventuelles migrations de données.
- **Vérifications exécutées** :
  - Build (`./gradlew assembleDebug` / `assembleRelease`) : OK / KO
  - Tests unitaires (`./gradlew :app:testDebugUnitTest`) : OK / KO (nombre de tests passés)
- **Points d’attention / Reste à faire** :
  - Éventuelles limitations ou étapes suivantes pour l’analyste.
```
