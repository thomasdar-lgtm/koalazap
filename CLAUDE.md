# Koalazap — reprise
- APK Android (Kotlin/Compose), S25 de Thomas. Réponses en français, courtes ; maquette à valider avant le vrai visuel.
- 0.x = appli d'essai : vérifier ce que la LG G5 (webOS) et la box Xiaomi (Android TV Remote v2) acceptent, puis identifier la télé de la chambre. Barre de son LG SN5 en optique (Sound Sync).
- `Lg.kt`, `AndroidTv.kt` : protocoles, sans dépendance Android ; testés dans `essai-local/` contre de faux appareils à chaque compilation.
- À chaque version : monter `versionCode` et `versionName` ; un push sur `main` compile et publie. Comptes rendus : branche `build-logs`.
