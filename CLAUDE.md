# Koalazap — reprise
- APK Android (Kotlin/Compose), S25 de Thomas. Réponses en français, courtes ; maquette à valider avant le vrai visuel.
- 0.x = appli d'essai : vérifier ce que la LG du salon OLED55G45LW (webOS, G4 et non G5) et la box Xiaomi (Android TV Remote v2) acceptent, puis identifier la télé de la chambre. Barre de son LG SN5 en optique (Sound Sync).
- `Lg.kt`, `AndroidTv.kt` : protocoles, sans dépendance Android ; testés dans `essai-local/` contre de faux appareils à chaque compilation.
- À chaque version : monter `versionCode` et `versionName` ; un push sur `main` compile et publie. Comptes rendus : branche `build-logs`.
- La LG du salon refuse le manifeste signé (« 403 blacklisted certificate ») : `Lg.kt` se présente alors sans signature. Conséquence : pas de réglages d'image.
