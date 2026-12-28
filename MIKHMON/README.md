# MIKHMON — sources nettoyées

Ce dossier contient les sources Mikhmon et les archives fournies : Mikhmon v3, v7112, v7135 et MIKHMON-AIO.

Les entrées de routeurs enregistrés ont été retirées des quatre `include/config.php` et des deux archives ZIP. Chaque configuration initialise maintenant une liste vide (`$data = array();`). Les versions Mikhmon, leur code et leurs fonctions, y compris les pages d’impression, sont conservés.

Ajoutez les routeurs uniquement dans la copie locale destinée à l’appareil. Ne publiez pas ensuite les fichiers `include/config.php` personnalisés : ils peuvent contenir des adresses et identifiants de routeur.
