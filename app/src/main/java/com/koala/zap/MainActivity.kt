package com.koala.zap

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** Tout est dessiné pour 360 de large : l'écran garde ses proportions quels que soient le zoom et la taille de police. */
@Composable
fun Echelle(contenu: @Composable () -> Unit) {
    val largeur = LocalContext.current.resources.displayMetrics.widthPixels
    CompositionLocalProvider(LocalDensity provides Density(largeur / 360f, 1f), content = contenu)
}

class MainActivity : ComponentActivity() {
    private val m: Modele by viewModels()

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            ZapTheme {
                Echelle {
                    val probleme = m.tele.erreur.ifEmpty { if (m.clims.liste.isNotEmpty()) m.clims.erreur else "" }
                    LaunchedEffect(probleme) { if (probleme.isNotEmpty()) { dire(probleme); m.tele.erreur = ""; if (m.clims.liste.isNotEmpty()) m.clims.erreur = "" } }
                    Box(Modifier.fillMaxSize()) {
                        Telecommande(m.vue(), m.actions)
                        val fermer = { m.panneau = null }
                        Tiroir(m.panneau != null, fermer) { (m.panneau ?: dernier)?.let { dernier = it; Contenu(it, fermer) } }
                    }
                }
            }
        }
    }

    /** Gardé pendant l'animation de fermeture. */
    private var dernier: Panneau? = null

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Contenu(p: Panneau, fermer: () -> Unit) {
        val t = m.tele
        when (p) {
            Panneau.AMBIANCES -> PanneauAmbiances(PIECES[m.piece], m::ambianceFilm, m::ambianceNuit, { m.toutEteindre(listOf(m.piece)) }) { m.toutEteindre(listOf(0, 1)) }
            Panneau.SOURCES -> PanneauEntrees("Sources", "La télé n'a pas donné ses prises.", t.entrees, t.appli, null) { t.ouvrir(it); fermer() }
            Panneau.APPLIS -> PanneauEntrees("Applis", "La télé n'a pas donné ses applis.", t.applis, t.appli, t::image) { t.ouvrir(it); fermer() }
            Panneau.CLAVIER -> PanneauClavier { t.ecrire(it) }
            Panneau.RELIER -> PanneauRelier(PIECES[m.piece], m.recherche, m.trouvees, m.alerte, m::relier, m::chercher)
            Panneau.COMPTE -> PanneauCompte(m.clims.occupe, m.clims.erreur) { a, b -> m.clims.connecter(a, b) { m.panneau = null } }
            Panneau.CLIM -> m.clim?.let { c -> PanneauClim(c.status["t_work_mode"] ?: "", c.status["t_fan_speed"] ?: "") { k, v -> m.clims.envoyer(c.puid, mapOf(k to v)) } }
            Panneau.REGLAGES -> PanneauReglages(
                BuildConfig.VERSION_NAME, m.teles.map { Triple(it.piece, it.nom, it.lien != Lien.NON_RELIEE) }, m.clims.relie,
                { i -> m.actions.piece(i); m.actions.relierTele() }, { if (m.clims.relie) m.clims.deconnecter() else m.panneau = Panneau.COMPTE }, ::envoyer,
            ) { m.panneau = Panneau.ESSAI }
            Panneau.ESSAI -> PanneauEssai(t.diagnostic, { t.reassocier() }, { t.diagnostiquer() }, ::envoyer)
        }
    }

    override fun onStart() { super.onStart(); m.demarrer() }
    override fun onStop() { m.arreter(); super.onStop() }

    /** Les boutons de volume du téléphone règlent la télé tant que Koalazap est ouverte. */
    override fun onKeyDown(code: Int, e: KeyEvent?): Boolean {
        if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) && m.tele.allumee) { m.tele.son(code == KeyEvent.KEYCODE_VOLUME_UP); return true }
        return super.onKeyDown(code, e)
    }
    override fun onKeyUp(code: Int, e: KeyEvent?) = if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) && m.tele.allumee) true else super.onKeyUp(code, e)

    private fun dire(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun envoyer() = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.rapport()), "Envoyer un rapport"))
}
