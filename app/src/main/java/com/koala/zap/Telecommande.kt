package com.koala.zap

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

val Fond = Color(0xFF0A0E16)
val Ivoire = Color(0xFFEEF1F6)
val Ambre = Color(0xFFFFC72E)
val Gris = Color(0xFFA3ADBF)
private val Chaud = Color(0xFFFF9A4A)
private val Froid = Color(0xFF6FC1FF)

enum class Section { TELE, CLIM }

data class ClimVue(val allumee: Boolean, val mode: String, val temp: Int, val dansPiece: String?, val nuit: Boolean)

/** Tout ce que l'écran montre. */
data class Vue(
    val piece: Int = 0,
    val section: Section = Section.TELE,
    val lien: Lien = Lien.RELIEE,
    val teleAllumee: Boolean = true,
    val teleTexte: String = "KoalaTV",
    val surKoalaTV: Boolean = true,
    val volume: Int? = 11,
    val muet: Boolean = false,
    val clim: ClimVue? = null,
    val climRelie: Boolean = true,
    val climTexte: String = "",
)

class Actions(
    val piece: (Int) -> Unit = {},
    val section: (Section) -> Unit = {},
    val marche: () -> Unit = {},
    val touche: (String) -> Unit = {},
    val son: (Boolean) -> Unit = {},
    val lecture: () -> Unit = {},
    val koalatv: () -> Unit = {},
    val panneau: (Panneau) -> Unit = {},
    val relierTele: () -> Unit = {},
    val temperature: (Int) -> Unit = {},
    val nuit: () -> Unit = {},
)

enum class Panneau { AMBIANCES, SOURCES, APPLIS, CLAVIER, REGLAGES, CLIM, RELIER, COMPTE, ESSAI }

/**
 * Appui avec vibration et léger enfoncement de la lumière. [repete] : l'action continue tant qu'on reste appuyé.
 */
fun Modifier.touche(nom: String, rayon: Float, repete: Boolean = false, voile: Boolean = true, action: () -> Unit) = composed {
    val agir by rememberUpdatedState(action); val haptique = LocalHapticFeedback.current; val scope = rememberCoroutineScope()
    var presse by remember { mutableStateOf(false) }
    val f by animateFloatAsState(if (presse) 1f else 0f, tween(if (presse) 40 else 180), label = "touche")
    semantics { contentDescription = nom; role = Role.Button; onClick { agir(); true } }
        .drawBehind { if (voile && f > 0) drawRoundRect(Color.White.copy(alpha = .13f * f), cornerRadius = CornerRadius(rayon.dp.toPx())) }
        .pointerInput(repete) {
            awaitEachGesture {
                awaitFirstDown()
                presse = true
                haptique.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (repete) {
                    agir()
                    val suite = scope.launch { delay(420); while (true) { agir(); delay(110) } }
                    try { waitForUpOrCancellation() } finally { suite.cancel(); presse = false }
                } else {
                    val fin = try { waitForUpOrCancellation() } finally { presse = false }
                    if (fin != null) agir()
                }
            }
        }
}

@Composable
fun Dessin(id: Int, taille: Int = 24, couleur: Color = Ivoire) = Icon(painterResource(id), null, Modifier.size(taille.dp), tint = couleur)

/** Écran dessiné sur une base de 360 de large. */
@Composable
fun Telecommande(v: Vue, a: Actions) {
    Box(Modifier.fillMaxSize().background(Fond)) {
        Box(Modifier.fillMaxWidth().height(780.dp)) {
            PieceVue(v, a)
            Box(Modifier.offset(y = 406.dp).fillMaxWidth().height(340.dp)) {
                if (v.section == Section.TELE) ClavierTele(v, a) else ClavierClim(v, a)
            }
            Choix(v, a)
        }
    }
}

@Composable
private fun PieceVue(v: Vue, a: Actions) {
    val image = if (v.piece == 0) (if (v.teleAllumee) R.drawable.salon_allume else R.drawable.salon_eteint) else if (v.teleAllumee) R.drawable.chambre_allumee else R.drawable.chambre_eteinte
    var glisse by remember { mutableStateOf(0f) }
    Box(
        Modifier.fillMaxWidth().height(382.dp).pointerInput(v.piece) {
            detectHorizontalDragGestures(onDragStart = { glisse = 0f }, onDragEnd = { if (glisse < -50.dp.toPx()) a.piece(1) else if (glisse > 50.dp.toPx()) a.piece(0) }) { _, d -> glisse += d }
        },
    ) {
        Crossfade(image, animationSpec = tween(500), label = "piece") { Image(painterResource(it), null, Modifier.fillMaxWidth().height(380.dp), contentScale = ContentScale.Crop) }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0xE005080F), .157f to Color(0x8805080F), .275f to Color(0x0005080F), .746f to Color(0x000A0E16), .916f to Color(0xE60A0E16), .992f to Fond, 1f to Fond,
                ),
            ),
        )
        Row(Modifier.padding(start = 12.dp, top = 30.dp)) {
            listOf("Salon", "Chambre").forEachIndexed { i, n ->
                val actif = v.piece == i
                Text(n, Modifier.touche(n, 12f, voile = false) { a.piece(i) }.padding(horizontal = 8.dp, vertical = 6.dp), color = if (actif) Ivoire else Ivoire.copy(alpha = .45f), fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 32.dp).size(46.dp).touche("Réglages", 23f) { a.panneau(Panneau.REGLAGES) }, contentAlignment = Alignment.Center) { Dessin(R.drawable.ic_reglages, 22) }

        // Marche de ce qui est choisi : télé ou clim
        val oui = if (v.section == Section.TELE) v.teleAllumee else v.clim?.allumee == true
        val utile = if (v.section == Section.TELE) v.lien != Lien.NON_RELIEE else v.clim != null
        if (utile) Box(
            Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 264.dp).size(54.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xF0262D3B), Color(0xF0121722)))).border(1.5.dp, if (oui) Ambre else Color.White.copy(alpha = .16f), CircleShape)
                .touche((if (oui) "Éteindre " else "Allumer ") + if (v.section == Section.TELE) "la télé" else "la clim", 27f) { a.marche() },
            contentAlignment = Alignment.Center,
        ) { Dessin(R.drawable.ic_marche, 25, if (oui) Ambre else Ivoire) }
    }
}

@Composable
private fun Choix(v: Vue, a: Actions) {
    val forme = RoundedCornerShape(20.dp)
    Row(
        Modifier.offset(y = 330.dp).padding(horizontal = 14.dp).fillMaxWidth().height(66.dp).clip(forme)
            .background(Brush.verticalGradient(listOf(Color(0xF01B212D), Color(0xF010151F)))).border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .05f))), forme),
    ) {
        @Composable fun part(s: Section, icone: Int, nom: String, detail: String) {
            val actif = v.section == s
            Box(Modifier.weight(1.2f).fillMaxHeight().background(if (actif) Color.White.copy(alpha = .06f) else Color.Transparent).touche("$nom, $detail", 0f) { a.section(s) }) {
                Row(Modifier.fillMaxSize().padding(start = 13.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Dessin(icone, 23, if (actif) Ivoire else Gris)
                    Column {
                        Text(nom, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = Ivoire)
                        Text(detail, fontSize = 12.5.sp, lineHeight = 16.sp, color = Gris, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (actif) Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 15.dp).fillMaxWidth().height(3.dp).background(Ambre, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)))
            }
        }
        part(Section.TELE, R.drawable.ic_tele, "Télé", v.teleTexte)
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = .07f)))
        part(Section.CLIM, R.drawable.ic_clim, "Clim", v.climTexte)
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = .07f)))
        Column(Modifier.weight(.74f).fillMaxHeight().touche("Ambiances", 0f) { a.panneau(Panneau.AMBIANCES) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Dessin(R.drawable.ic_ambiances, 22, Gris); Text("Ambiances", fontSize = 11.sp, lineHeight = 14.sp, color = Gris)
        }
    }
}

/** Place un élément centré en (x, y), dans les unités du rendu 3D : 1 = 100, origine au centre, y vers le haut. */
@Composable
private fun Pose(x: Float, y: Float, l: Float, h: Float, m: Modifier = Modifier, contenu: @Composable BoxScope.() -> Unit = {}) =
    Box(Modifier.offset((180 + 100 * x - 50 * l).dp, (170 - 100 * y - 50 * h).dp).size((100 * l).dp, (100 * h).dp).then(m), Alignment.Center, content = contenu)

@Composable
private fun BoxScope.ARelier(titre: String, bouton: String, action: () -> Unit) = Column(Modifier.align(Alignment.Center).padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(titre, color = Ivoire, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (bouton.isNotEmpty()) { Spacer(Modifier.height(18.dp)); Bouton(bouton, Modifier.width(220.dp), fond = Ambre, taille = 16.sp, hauteur = 54.dp, action = action) }
}

@Composable
private fun BoxScope.ClavierTele(v: Vue, a: Actions) {
    if (v.lien == Lien.NON_RELIEE) { ARelier("La télé ${if (v.piece == 0) "du salon" else "de la chambre"} n'est pas encore reliée", "Chercher la télé", a.relierTele); return }
    if (v.lien == Lien.A_ACCEPTER) { ARelier("Accepte la demande affichée sur la télé, avec sa télécommande", "") {}; return }
    val attenue by animateFloatAsState(if (v.teleAllumee) 1f else .42f, label = "attenue")
    Box(Modifier.fillMaxSize().alpha(attenue)) {
        Image(painterResource(R.drawable.clavier_tele), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        var sens by remember { mutableStateOf<Float?>(null) }
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(180.dp.toPx(), 100.dp.toPx()); val r = 43.6f.dp.toPx()
            drawCircle(Color(0xFF0A0D14), r, c, style = Stroke(5.4f.dp.toPx()))
            if (v.teleAllumee) { drawCircle(Ambre.copy(alpha = .16f), r, c, style = Stroke(9.dp.toPx())); drawCircle(Ambre, r, c, style = Stroke(2.6f.dp.toPx())) } else drawCircle(Color(0xFF39414F), r, c, style = Stroke(2.6f.dp.toPx()))
            sens?.let { s -> val q = 72.dp.toPx(); drawArc(Color.White.copy(alpha = .12f), s - 40, 80f, false, c - Offset(q, q), Size(2 * q, 2 * q), style = Stroke(46.dp.toPx())) }
        }
        @Composable fun fleche(nom: String, code: String, icone: Int, x: Float, y: Float, l: Float, h: Float, angle: Float) = Pose(
            x, y, l, h,
            Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); sens = angle; try { waitForUpOrCancellation() } finally { sens = null } } }
                .touche(nom, 0f, repete = true, voile = false) { a.touche(code) },
        ) { Dessin(icone, 30) }
        fleche("Haut", "UP", R.drawable.ic_haut, 0f, 1.42f, 1.0f, .50f, 270f)
        fleche("Bas", "DOWN", R.drawable.ic_bas, 0f, -.02f, 1.0f, .50f, 90f)
        fleche("Gauche", "LEFT", R.drawable.ic_gauche, -.72f, .70f, .50f, .94f, 180f)
        fleche("Droite", "RIGHT", R.drawable.ic_droite, .72f, .70f, .50f, .94f, 0f)
        Pose(0f, .70f, .82f, .82f, Modifier.touche("OK", 41f) { a.touche("ENTER") }) { Text("OK", color = Color(0xFF141923), fontSize = 21.sp, fontWeight = FontWeight.Bold) }

        Pose(-1.4f, 1.32f, .56f, .66f, Modifier.touche("Son plus", 27f, repete = true) { a.son(true) }) { Dessin(R.drawable.ic_plus, 25) }
        Pose(-1.4f, .08f, .56f, .66f, Modifier.touche("Son moins", 27f, repete = true) { a.son(false) }) { Dessin(R.drawable.ic_moins, 25) }
        Pose(-1.4f, .70f, .56f, .56f) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(if (v.muet) "–" else v.volume?.toString() ?: "", color = Ivoire, fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold); Text(if (v.muet) "Muet" else "Son", color = if (v.muet) Ambre else Gris, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold) } }
        Pose(1.4f, 1.32f, .56f, .66f, Modifier.touche("Chaîne suivante", 27f) { a.touche("CHANNELUP") }) { Dessin(R.drawable.ic_haut, 25) }
        Pose(1.4f, .08f, .56f, .66f, Modifier.touche("Chaîne précédente", 27f) { a.touche("CHANNELDOWN") }) { Dessin(R.drawable.ic_bas, 25) }
        Pose(1.4f, .70f, .56f, .40f) { Text("Chaîne", color = Gris, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }

        @Composable fun rang(i: Int, nom: String, icone: Int, action: () -> Unit) = Pose(-1.26f + i * .84f, -.645f, .74f, .50f, Modifier.touche(nom, 16f) { action() }) { Dessin(icone, 24) }
        rang(0, "Retour", R.drawable.ic_retour) { a.touche("BACK") }
        rang(1, "Accueil de la télé", R.drawable.ic_accueil) { a.touche("HOME") }
        rang(2, "Muet", R.drawable.ic_muet) { a.touche("MUTE") }
        rang(3, "Lecture ou pause", R.drawable.ic_lecture) { a.lecture() }
        @Composable fun bas(i: Int, nom: String, icone: Int, actif: Boolean = false, action: () -> Unit) = Pose(-1.26f + i * .84f, -1.285f, .74f, .62f, Modifier.touche(nom, 16f) { action() }) {
            val c = if (actif) Ambre else Color(0xFFC9D0DC)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) { Dessin(icone, 22, c); Text(nom, color = c, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold) }
        }
        bas(0, "KoalaTV", R.drawable.ic_koalatv, v.surKoalaTV && v.teleAllumee) { a.koalatv() }
        bas(1, "Sources", R.drawable.ic_sources) { a.panneau(Panneau.SOURCES) }
        bas(2, "Applis", R.drawable.ic_applis) { a.panneau(Panneau.APPLIS) }
        bas(3, "Clavier", R.drawable.ic_clavier) { a.panneau(Panneau.CLAVIER) }
    }
}

/** Angle d'une température sur la molette : 16° en bas à gauche, 32° en bas à droite. */
internal fun temperatureSous(dx: Float, dy: Float): Int? {
    var g = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble())); if (g < -90) g += 360
    val f = (225 - g) / 270
    if (f < -.12 || f > 1.12) return null
    return (16 + f.coerceIn(0.0, 1.0) * 16).roundToInt()
}

@Composable
private fun BoxScope.ClavierClim(v: Vue, a: Actions) {
    val c = v.clim
    if (c == null) {
        if (!v.climRelie) ARelier("Relie tes clims avec ton compte ConnectLife, comme dans Koalair", "Relier les clims") { a.panneau(Panneau.COMPTE) } else ARelier(v.climTexte.ifEmpty { "Recherche des clims…" }, "") {}
        return
    }
    val actuel by rememberUpdatedState(c); val haptique = LocalHapticFeedback.current
    Image(painterResource(R.drawable.clavier_clim), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            val centre = Offset(180.dp.toPx(), 120.dp.toPx())
            awaitEachGesture {
                val d = awaitFirstDown(); val r = hypot(d.position.x - centre.x, d.position.y - centre.y) / 100.dp.toPx()
                if (r < .78f || r > 1.32f || !actuel.allumee) return@awaitEachGesture
                var dernier = actuel.temp; var bouge = false
                while (true) {
                    val e = awaitPointerEvent().changes.first(); if (!e.pressed) break
                    if (!bouge && (e.position - d.position).getDistance() < 10.dp.toPx()) continue
                    bouge = true; e.consume()
                    temperatureSous(e.position.x - centre.x, e.position.y - centre.y)?.let { t -> if (t != dernier) { dernier = t; haptique.performHapticFeedback(HapticFeedbackType.TextHandleMove); a.temperature(t) } }
                }
            }
        },
    ) {
        if (c.allumee) {
            val teinte = when (c.mode) { "1" -> Chaud; "2" -> Froid; else -> Ivoire }; val centre = Offset(180.dp.toPx(), 120.dp.toPx()); val u = 100.dp.toPx()
            for (i in 0..((c.temp - 16) * 40 / 16f).roundToInt()) {
                val g = Math.toRadians(225.0 - 270.0 * i / 40); val dir = Offset(cos(g).toFloat(), -sin(g).toFloat())
                val p = centre + dir * (1.101f * u); val q = centre + dir * (1.171f * u)
                drawLine(teinte.copy(alpha = .22f), p, q, 7.dp.toPx(), StrokeCap.Round); drawLine(teinte, p, q, 2.4f.dp.toPx(), StrokeCap.Round)
            }
        }
    }
    Pose(0f, .50f, 1.5f, 1.5f) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (c.allumee) MODES.firstOrNull { it.first == c.mode }?.second ?: "" else "Éteinte", color = Gris, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
            Text("${c.temp}°", Modifier.padding(start = 14.dp), color = if (c.allumee) Ivoire else Gris, fontSize = 60.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp)
            if (c.dansPiece != null) Text("${c.dansPiece}° dans la pièce", color = Gris, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
    }
    Pose(-1.5f, -.57f, .52f, .52f, Modifier.touche("Moins chaud", 26f, repete = true) { a.temperature(c.temp - 1) }) { Dessin(R.drawable.ic_moins, 22) }
    Pose(1.5f, -.57f, .52f, .52f, Modifier.touche("Plus chaud", 26f, repete = true) { a.temperature(c.temp + 1) }) { Dessin(R.drawable.ic_plus, 22) }
    @Composable fun bas(x: Float, nom: String, icone: Int, actif: Boolean, action: () -> Unit) = Pose(x, -1.225f, 1.56f, .66f, Modifier.touche(nom, 19f) { action() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Dessin(icone, 22, if (actif) Ambre else Ivoire); Text(nom, color = if (actif) Ambre else Ivoire, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
    }
    bas(-.86f, "Mode nuit", R.drawable.ic_lune, c.nuit) { a.nuit() }
    bas(.86f, "Réglages", R.drawable.ic_reglages, false) { a.panneau(Panneau.CLIM) }
}
