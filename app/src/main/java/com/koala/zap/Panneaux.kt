package com.koala.zap

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Plaque = Color(0xFF141A25)
private val Creux = Color(0xFF212938)

@Composable
fun BoxScope.Tiroir(ouvert: Boolean, fermer: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    if (ouvert) BackHandler(onBack = fermer)
    AnimatedVisibility(ouvert, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)).clickable(remember { MutableInteractionSource() }, null, onClick = fermer))
    }
    AnimatedVisibility(ouvert, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        val forme = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(Modifier.fillMaxWidth().clip(forme).background(Plaque).border(1.dp, Color.White.copy(alpha = .09f), forme).clickable(remember { MutableInteractionSource() }, null) {}.navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 18.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp).clip(CircleShape).background(Color(0xFF3A4457)))
            Spacer(Modifier.height(16.dp)); contenu()
        }
    }
}

@Composable private fun Titre(t: String) = Text(t, Modifier.padding(bottom = 10.dp), color = Ivoire, fontSize = 23.sp, fontWeight = FontWeight.Bold)
@Composable private fun Note(t: String, c: Color = Gris) = Text(t, Modifier.padding(vertical = 6.dp), color = c, fontSize = 14.sp, lineHeight = 19.sp)

@Composable
private fun Ligne(nom: String, detail: String = "", icone: Int? = null, actif: Boolean = false, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).appui(17.dp, action = action).background(Creux).border(1.dp, if (actif) Ambre else Color.White.copy(alpha = .06f), RoundedCornerShape(17.dp)).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (icone != null) Dessin(icone, 24, if (actif) Ambre else Ivoire)
        Column(Modifier.weight(1f)) {
            Text(nom, color = if (actif) Ambre else Ivoire, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (detail.isNotEmpty()) Text(detail, color = Gris, fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun Champ(valeur: String, nom: String, secret: Boolean = false, type: KeyboardType = KeyboardType.Text, fin: ImeAction = ImeAction.Next, valider: () -> Unit = {}, change: (String) -> Unit) =
    OutlinedTextField(
        valeur, change, Modifier.fillMaxWidth().padding(vertical = 4.dp), singleLine = true, label = { Text(nom, color = Gris) }, shape = RoundedCornerShape(16.dp),
        textStyle = TextStyle(fontFamily = Raleway, fontSize = 17.sp, color = Ivoire, fontFeatureSettings = "lnum"),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = fin, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onDone = { valider() }, onSend = { valider() }),
    )

@Composable
fun PanneauAmbiances(piece: String, film: () -> Unit, nuit: () -> Unit, eteindre: () -> Unit, tout: () -> Unit) {
    Titre("Ambiances")
    Ligne("Soirée télé", "Allume la télé et ouvre KoalaTV", R.drawable.ic_film) { film() }
    Ligne("Je me couche", "Éteint la télé, clim en mode nuit", R.drawable.ic_lune) { nuit() }
    Ligne("Éteindre ${if (piece == "Salon") "le salon" else "la chambre"}", "Télé et clim", R.drawable.ic_marche) { eteindre() }
    Ligne("Tout éteindre", "Salon et chambre", R.drawable.ic_accueil) { tout() }
}

@Composable
fun PanneauEntrees(titre: String, vide: String, liste: List<Lg.Entree>, actuelle: String, image: (suspend (String) -> ByteArray?)?, choisir: (String) -> Unit) {
    Titre(titre)
    if (liste.isEmpty()) Note(vide)
    Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
        if (image == null) liste.forEach { Ligne(it.nom, icone = R.drawable.ic_prise, actif = it.id == actuelle) { choisir(it.id) } }
        else liste.chunked(4).forEach { rang ->
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rang.forEach { e ->
                    val logo by produceState<ImageBitmap?>(null, e.id) { value = if (e.icone.isEmpty()) null else image(e.icone)?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() } }
                    Column(Modifier.weight(1f).appui(16.dp) { choisir(e.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)).background(Creux).border(1.5.dp, if (e.id == actuelle) Ambre else Color.White.copy(alpha = .06f), RoundedCornerShape(18.dp)), Alignment.Center) {
                            logo?.let { Image(it, null, Modifier.size(62.dp), contentScale = ContentScale.Crop) } ?: Text(e.nom.take(1).uppercase(), color = Ivoire, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(e.nom, Modifier.padding(top = 5.dp), color = if (e.id == actuelle) Ambre else Gris, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - rang.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PanneauClavier(envoyer: (String) -> Unit) {
    var t by remember { mutableStateOf("") }
    val partir = { if (t.isNotEmpty()) { envoyer(t); t = "" } }
    Titre("Écrire sur la télé"); Note("Place-toi d'abord dans un champ de texte sur la télé.")
    Champ(t, "Texte", fin = ImeAction.Send, valider = partir) { t = it }
    Spacer(Modifier.height(10.dp)); Bouton("Envoyer", Modifier.fillMaxWidth(), fond = Ambre, taille = 16.sp, hauteur = 54.dp, action = partir)
}

@Composable
fun PanneauRelier(piece: String, recherche: Boolean, trouvees: List<Appareil>?, alerte: String, choisir: (Appareil) -> Unit, chercher: () -> Unit) {
    Titre("Télé ${if (piece == "Salon") "du salon" else "de la chambre"}")
    if (recherche) Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = Ambre, strokeWidth = 3.dp); Text("Recherche sur le Wi-Fi, environ 30 secondes", Modifier.padding(start = 14.dp), color = Ivoire, fontSize = 15.sp) }
    trouvees?.forEach { Ligne(it.nom, it.modele, R.drawable.ic_tele) { choisir(it) } }
    if (alerte.isNotEmpty()) Note(alerte, Rouge)
    if (!recherche) { Spacer(Modifier.height(10.dp)); Bouton("Chercher encore", Modifier.fillMaxWidth(), fond = Creux, encre = Ivoire, taille = 16.sp, hauteur = 54.dp, action = chercher) }
}

@Composable
fun PanneauCompte(occupe: Boolean, erreur: String, connecter: (String, String) -> Unit) {
    var mail by remember { mutableStateOf("") }; var mdp by remember { mutableStateOf("") }
    val partir = { if (mail.isNotBlank() && mdp.isNotEmpty() && !occupe) connecter(mail, mdp) }
    Titre("Relier les clims"); Note("Le même compte ConnectLife que dans Koalair. Il reste sur ce téléphone.")
    Champ(mail, "E-mail", type = KeyboardType.Email) { mail = it }
    Champ(mdp, "Mot de passe", secret = true, type = KeyboardType.Password, fin = ImeAction.Done, valider = partir) { mdp = it }
    if (erreur.isNotEmpty()) Note(erreur, Rouge)
    Spacer(Modifier.height(10.dp)); Bouton(if (occupe) "Connexion…" else "Se connecter", Modifier.fillMaxWidth(), fond = Ambre, taille = 16.sp, hauteur = 54.dp, action = partir)
}

@Composable
private fun Puces(liste: List<Pair<String, String>>, choix: String, choisir: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    liste.chunked(3).forEach { r ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.forEach { (k, n) -> Box(Modifier.weight(1f).appui(15.dp) { choisir(k) }.background(Creux).border(1.5.dp, if (k == choix) Ambre else Color.White.copy(alpha = .06f), RoundedCornerShape(15.dp)).height(50.dp), Alignment.Center) { Text(n, color = if (k == choix) Ambre else Ivoire, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) } }
            repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun PanneauClim(mode: String, vitesse: String, changer: (String, String) -> Unit) {
    Titre("Réglages de la clim")
    Note("Mode"); Puces(MODES, mode) { changer("t_work_mode", it) }
    Note("Ventilation"); Puces(VITESSES, vitesse) { changer("t_fan_speed", it) }
}

@Composable
fun PanneauEssai(reassocier: () -> Unit, essai: (Int) -> Unit) {
    Titre("Essai des touches")
    Ligne("Associer à nouveau", "Oublie l'accord actuel ; accepte la demande qui s'affiche sur la télé", R.drawable.ic_tele) { reassocier() }
    Note("Mets la télé sur son écran d'accueil, puis touche chaque ligne et regarde si la télé réagit")
    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
    listOf("1. Flèche bas" to "Méthode actuelle", "2. Flèche bas" to "Connexion neuve", "3. Flèche bas" to "Connexion non chiffrée",
        "4. Pause" to "Commandes de lecture, pendant une vidéo", "5. Lecture" to "Commandes de lecture, pendant une vidéo",
        "6. Son +" to "Touche de télécommande, méthode actuelle", "7. Son +" to "Touche de télécommande, non chiffrée",
        "8. Son de la télé + 2" to "Réglage direct, le chiffre est noté dans le rapport", "9. OK" to "Touche Entrée du clavier de la télé",
    ).forEachIndexed { i, (n, d) -> Ligne(n, d) { essai(i + 1) } }
    }
}

@Composable
fun PanneauReglages(version: String, pieces: List<Triple<String, String, Boolean>>, climRelie: Boolean, relier: (Int) -> Unit, compte: () -> Unit, rapport: () -> Unit, essai: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Titre("Réglages") }; Text("Koalazap $version", color = Gris, fontSize = 13.sp) }
    pieces.forEachIndexed { i, (nom, modele, reliee) ->
        Ligne("Télé ${if (nom == "Salon") "du salon" else "de la chambre"}", if (reliee) modele.ifEmpty { "Reliée" } + ". Touche pour la remplacer" else "Touche pour la relier", R.drawable.ic_tele) { relier(i) }
    }
    Ligne("Clims", if (climRelie) "Reliées. Touche pour te déconnecter" else "Touche pour les relier", R.drawable.ic_clim) { compte() }
    Ligne("Essai des touches", "Pour trouver ce que ta télé accepte", R.drawable.ic_tele) { essai() }
    Ligne("Envoyer un rapport", "En cas de souci, à coller dans la conversation avec Claude", R.drawable.ic_sources) { rapport() }
}
