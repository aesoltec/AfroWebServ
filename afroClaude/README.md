# AfroWebServ — version Claude corrigée

Cette copie conserve la version source AfroWebServ 10.5, indépendante de l’application Android Google AI Studio à la racine du dépôt.

## Corrections incluses

- Le wizard vérifie le Device Mode et ne lance plus silencieusement une configuration si RouterOS refuse le planificateur.
- Les erreurs des commandes RouterOS sont inscrites dans le journal sous `AfroSetup`.
- Le portail fourni est intégré dans `assets/portail-hotspot/`, avec toutes ses pages, styles, scripts, images et fichiers XML.
- L’envoi FTP et l’export ZIP conservent les sous-dossiers et les fichiers binaires.

## Compilation

Consultez [LISEZMOI.txt](LISEZMOI.txt) et [build.sh](build.sh). Le ZIP Mikhmon `assets/htdocs.zip`, le SDK Android et la clé privée de signature doivent être fournis localement. Ne placez jamais `pass.txt` ni un keystore dans Git.
