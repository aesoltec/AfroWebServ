# AfroWebServ (par AESOLTEC AFRIQUE)

Application Android moderne conçue en **Kotlin** et **Jetpack Compose** (Material Design 3) pour l'administration et la supervision des équipements réseau **MikroTik**, la gestion de **Hotspots / Wi-Fi zones**, le scan d'adresses IP, le diagnostic d'antennes et l'impression de tickets prépayés.

Développée pour **AESOLTEC AFRIQUE** (Ouagadougou, Burkina Faso).

---

## Fonctionnalités Principales

### 1. Accueil & Gestionnaires Mikhmon
- **Supervision multi-routeurs** : Profils Mikhmon v3, v7112, v7135, MIKHMON-AIO et ajout personnalisé.
- **Alerte de sécurité** : Détection automatique des mots de passe par défaut (`1234`).
- **Coffre-fort chiffré (Vault .aws)** : Sauvegarde et restauration complètes chiffrées en **AES-256-GCM** avec dérivation **PBKDF2** (210 000 itérations), 100% compatible avec les archives historiques.
- **Maintien en activité (Keep-Alive)** : Raccourci vers les exemptions d'optimisation de batterie pour un fonctionnement ininterrompu.

### 2. Assistant de Configuration MikroTik (Wizard)
- **Découverte automatique MNDP** : Détection des routeurs MikroTik sur le réseau local via protocole UDP 5678.
- **Secours par MAC** : Configuration d'urgence pour routeurs réinitialisés sans adresse IP.
- **Générateur de Script RouterOS (.rsc)** :
  - Pont local LAN (bridge1, ether2 à ether5) et port WAN Internet (ether1).
  - Serveur Hotspot complet avec pool DHCP, DNS (`wifi.zone`), profils de débit et adresses par MAC.
  - Règles de protection pare-feu et masquage (NAT masquerade).
  - Anti-partage de connexion (règle TTL=1).
  - Serveur PPPoE, authentification RADIUS et interconnexion ZeroTier.
- **Générateur de Portail Captif (ZIP)** : Création instantanée des pages de connexion personnalisées (`login.html`, `alogin.html`, `status.html`, `style.css`) avec marque, slogan, contacts et grille tarifaire.

### 3. Scanner d'Adresses IP
- **Balayage rapide multithread** : Plage jusqu'à 1024 adresses IP par coroutines.
- **Sondes complètes** :
  - Ping ICMP et extraction de la valeur TTL.
  - Détection des ports ouverts (WinBox 8291, API MikroTik 8728, Web 80/443/8080/8443, SSH, Telnet, DNS, Samba 445, RTSP 554, Impression 9100/631).
  - Résolution NetBIOS (UDP 137), mDNS inverse (UDP 5353) et UPnP SSDP (UDP 1900).
  - Identification des fabricants via la base de données IEEE OUI.
  - Estimation de l'OS (RouterOS, airOS, Windows, iOS, Android, Linux).
- **Exportation des résultats** : Formats **CSV (Excel)**, **Texte brut (.txt)** et **XML**.

### 4. Gestionnaire d'Antennes & Points d'Accès
- **Détection réseau active** : Protocole de découverte Ubiquiti (UDP 10001) et sonde HTTP des marques leaders.
- **Guides par constructeur** : Ubiquiti (LiteBeam, NanoStation, PowerBeam), Cudy, Grandstream (GWN76xx/ELR), Tenda, Wavlink, Comfast et MikroTik.
- **Suivi de parc d'antennes** : Surveillance en temps réel de l'état en ligne (🟢 / 🔴), renommage et accès rapide.
- **Mode Point d'Accès MikroTik (AP)** : Générateur de configuration transparent ponté.

### 5. AfroBox (Gestion Rapide MikroTik API)
- Connexion directe au service API RouterOS (port 8728).
- Affichage de la charge CPU, uptime, mémoire libre et version de RouterOS.
- Liste des utilisateurs Hotspot connectés en direct avec déconnexion à distance.
- Générateur de lots de tickets avec impression directe de planches de tickets via `PrintManager`.
- Consultation des baux DHCP actifs.

### 6. Navigateur WebFig Intégré
- Détection automatique des ports web ouverts (80, 443, 8080, 8443).
- Bascule Mode Bureau / Mobile (User-Agent).
- Prise en charge des certificats SSL auto-signés.
- Impression native via `window.print` et passerelle Android `PrintManager`.

### 7. Informations & Services AESOLTEC
- Présentation de l'entreprise et engagements techniques.
- Catalogue de prestations : Informatique, Réseaux & télécoms, Wi-Fi zones, Vidéosurveillance, Électricité avec demande de devis instantanée sur WhatsApp.
- Raccourcis d'appel direct, SMS, e-mail et partage de fiche entreprise.
- Schémas de câblage et foire aux questions détaillée.

---

## Architecture Technique
- **Plateforme** : Android SDK 36 (Android 16+), minSdk 26 (Android 8.0 Oreo).
- **Framework UI** : Jetpack Compose avec Material Design 3.
- **Langage** : Kotlin 2.1 avec Coroutines & Flow.
- **Chiffrement** : AES-256-GCM via PBKDF2WithHmacSHA256 (`javax.crypto`).
- **Réseau** : Sockets TCP/UDP natifs, DatagramSocket multicast.
