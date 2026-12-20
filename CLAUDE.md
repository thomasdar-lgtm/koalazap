# Koalazap — reprise
- APK Android (Kotlin/Compose), S25 de Thomas. Réponses en français, courtes ; maquette à valider avant tout changement visuel (il veut un rendu travaillé et sérieux).
- Deux pièces : Salon (LG OLED55G45LW au rez-de-chaussée, barre de son SN5 en optique, KoalaTV installée dessus) et Chambre à l'étage (LG 4K de plus de 10 ans, box Xiaomi branchée dessus, peu utilisée). Clims par ConnectLife, code repris de Koalair.
- Images 3D : scripts Blender (bpy) dans `rendus/`, exportées en webp par `exp.py`. Les commandes utilisent les mêmes coordonnées que le rendu (`Pose` dans `Telecommande.kt`, 1 unité = 100 dp).
- `Lg.kt` : la LG du salon refuse le manifeste signé, association sans signature. `AndroidTv.kt` (box) : testé, pas encore branché à l'écran.
- `essai-local/` : faux appareils ; `telephone.py` = essai complet sur téléphone virtuel (branche `essai-logs`). Comptes rendus de compilation : `build-logs`.
- À chaque version : monter `versionCode` et `versionName` ; un push sur `main` compile et publie.
- À faire : box dans les sources de la chambre, bouton du panneau rapide, widget, lampes un jour.
