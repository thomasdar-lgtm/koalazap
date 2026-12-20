package com.koala.zap

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bleu = Color(0xFF253661)
private val Vert = Color(0xFF7CE3A1)

@Composable
private fun Page(contenu: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().fondZap()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().imePadding().padding(horizontal = 18.dp, vertical = 12.dp), content = contenu)
}

@Composable
private fun Grand(t: String) = Text(t, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)

@Composable
private fun Carte(contenu: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Carte).border(1.dp, Trait, RoundedCornerShape(22.dp)).padding(16.dp), content = contenu)

@Composable
fun Accueil(appareils: List<Appareil>?, recherche: Boolean, alerte: String, teste: (Appareil) -> Boolean, surChercher: () -> Unit, surTester: (Appareil) -> Unit, surRapport: () -> Unit) = Page {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(56.dp).clip(RoundedCornerShape(17.dp)).border(1.dp, Trait, RoundedCornerShape(17.dp)))
        Column(Modifier.padding(start = 12.dp)) {
            Text(buildAnnotatedString { append("Koala"); withStyle(SpanStyle(color = Jaune)) { append("zap") } }, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = (-.6).sp)
            Text("Essai ${BuildConfig.VERSION_NAME}", color = Sourd, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(18.dp))
    if (appareils.isNullOrEmpty()) {
        Text("Allume les télés et la box, avec le téléphone sur le même Wi-Fi.", color = Doux, fontSize = 16.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(16.dp))
    } else {
        appareils.forEach { a ->
            Carte {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(a.nom, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Text("${a.marque} ${a.modele}".trim().ifEmpty { "Modèle pas encore connu" }, Modifier.padding(top = 2.dp), color = Doux, fontSize = 14.sp)
                        if (teste(a)) Text("Testé", Modifier.padding(top = 2.dp), color = Vert, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        else if (a.genre == Genre.AUTRE) Text("Repéré, pas encore pilotable", Modifier.padding(top = 2.dp), color = Sourd, fontSize = 13.sp)
                    }
                    if (a.genre != Genre.AUTRE) Bouton(if (teste(a)) "Refaire" else "Tester", fond = if (teste(a)) Bleu else Jaune, encre = if (teste(a)) Color.White else Nuit) { surTester(a) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    if (!recherche && !appareils.isNullOrEmpty() && appareils.none { it.genre == Genre.BOX }) Text("Box pas trouvée ? Affiche-la sur la télé, puis cherche encore.", Modifier.padding(vertical = 8.dp), color = Doux, fontSize = 15.sp, lineHeight = 20.sp)
    if (alerte.isNotEmpty()) Text(alerte, Modifier.padding(vertical = 8.dp), color = Rouge, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    if (recherche) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), color = Jaune, strokeWidth = 3.dp)
            Text("Recherche, environ 30 secondes", Modifier.padding(start = 12.dp), color = Doux, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    } else Bouton(if (appareils == null) "Chercher mes appareils" else "Chercher encore", Modifier.fillMaxWidth(), fond = if (appareils.isNullOrEmpty()) Jaune else Bleu, encre = if (appareils.isNullOrEmpty()) Nuit else Color.White, taille = 16.sp, hauteur = 56.dp, action = surChercher)
    if (!appareils.isNullOrEmpty()) { Spacer(Modifier.height(10.dp)); Bouton("Envoyer le rapport", Modifier.fillMaxWidth(), taille = 16.sp, hauteur = 56.dp, fond = if (appareils.any(teste)) Jaune else Bleu, encre = if (appareils.any(teste)) Nuit else Color.White, action = surRapport) }
}

@Composable
fun Connexion(e: Ecran.Connexion, surCode: (String) -> Unit, surReessayer: () -> Unit, surQuitter: () -> Unit) = Page {
    var code by remember(e.code) { mutableStateOf("") }
    Text(e.a.nom, color = Sourd, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Grand(e.etat)
    Spacer(Modifier.height(20.dp))
    when {
        e.code -> {
            OutlinedTextField(
                code, { v -> code = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6) }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(fontFamily = Raleway, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, textAlign = TextAlign.Center, color = Color.White, fontFeatureSettings = "lnum"),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { if (code.length == 6) surCode(code) },
            )
            Spacer(Modifier.height(14.dp))
            Bouton("Valider", Modifier.fillMaxWidth(), taille = 17.sp, hauteur = 56.dp) { if (code.length == 6) surCode(code) }
        }
        e.erreur -> Bouton("Réessayer", Modifier.fillMaxWidth(), taille = 17.sp, hauteur = 56.dp, action = surReessayer)
        else -> CircularProgressIndicator(Modifier.size(36.dp), color = Jaune)
    }
    Spacer(Modifier.height(10.dp))
    Bouton("Revenir", Modifier.fillMaxWidth(), fond = Bleu, encre = Color.White, taille = 15.sp, hauteur = 52.dp, action = surQuitter)
}

@Composable
fun Test(a: Appareil, n: Int, etapes: List<Etape>, retour: String, surAction: (String, String) -> Unit, surReponse: (Verdict) -> Unit, surQuitter: () -> Unit) = Page {
    val e = etapes[n]
    Text("${a.nom}, ${n + 1} sur ${etapes.size}", color = Sourd, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    LinearProgressIndicator({ (n + 1f) / etapes.size }, Modifier.padding(vertical = 10.dp).fillMaxWidth(), color = Jaune, trackColor = Bleu, drawStopIndicator = {})
    Grand(e.titre)
    Text(e.consigne, Modifier.padding(top = 6.dp, bottom = 18.dp), color = Doux, fontSize = 16.sp, lineHeight = 22.sp)
    @Composable fun b(p: Pair<String, String>, m: Modifier, h: Int = 60) = Bouton(p.first, m, fond = Bleu, encre = Color.White, taille = if (p.first.length == 1) 26.sp else 16.sp, hauteur = h.dp) { surAction(p.second, p.first) }
    if (e.id == "fleches") {
        val t = e.boutons.associateBy { it.first }
        Column(Modifier.align(Alignment.CenterHorizontally).width(264.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b(t.getValue("↑"), Modifier.align(Alignment.CenterHorizontally).width(82.dp), 68)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("←", "OK", "→").forEach { b(t.getValue(it), Modifier.weight(1f), 68) } }
            b(t.getValue("↓"), Modifier.align(Alignment.CenterHorizontally).width(82.dp), 68)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Retour", "Accueil").forEach { b(t.getValue(it), Modifier.weight(1f), 54) } }
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { e.boutons.forEach { b(it, Modifier.weight(1f)) } }
    Text(retour, Modifier.padding(top = 12.dp).heightIn(min = 40.dp), color = if (retour.startsWith("Échec")) Rouge else Sourd, fontSize = 14.sp, lineHeight = 19.sp)
    Spacer(Modifier.height(8.dp))
    Carte {
        Text(e.question, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Bouton("Oui", Modifier.weight(1f), taille = 17.sp, hauteur = 54.dp) { surReponse(Verdict.OUI) }
            Bouton("Non", Modifier.weight(1f), fond = Bleu, encre = Color.White, taille = 17.sp, hauteur = 54.dp) { surReponse(Verdict.NON) }
        }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Bouton("Arrêter", Modifier.weight(1f), fond = Color.Transparent, encre = Sourd, action = surQuitter)
        Bouton("Passer", Modifier.weight(1f), fond = Color.Transparent, encre = Sourd) { surReponse(Verdict.PASSE) }
    }
}

@Composable
fun Fin(a: Appareil, resultats: List<Pair<String, Verdict?>>, surSuite: () -> Unit, surRapport: () -> Unit) = Page {
    Text(a.nom, color = Sourd, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Grand("Test terminé")
    Spacer(Modifier.height(16.dp))
    Carte {
        resultats.forEach { (t, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(t, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(when (v) { Verdict.OUI -> "Marche"; Verdict.NON -> "Ne marche pas"; else -> "Pas testé" }, color = when (v) { Verdict.OUI -> Vert; Verdict.NON -> Rouge; else -> Sourd }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Bouton("Tester un autre appareil", Modifier.fillMaxWidth(), taille = 16.sp, hauteur = 56.dp, action = surSuite)
    Spacer(Modifier.height(10.dp))
    Bouton("Envoyer le rapport", Modifier.fillMaxWidth(), fond = Bleu, encre = Color.White, taille = 16.sp, hauteur = 56.dp, action = surRapport)
}
