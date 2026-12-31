package com.koala.zap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-w360dp-h780dp-xxhdpi")
class EcransTest {
    @get:Rule val r = createComposeRule()
    private val chauffe = ClimVue(true, "1", 21, "20", false)
    private fun photo(n: String, c: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) { r.setContent { ZapTheme { Echelle { Box(Modifier.fillMaxSize()) { c() } } } }; r.waitForIdle(); r.onRoot().captureRoboImage("build/captures/$n.png") }

    @Test fun salon() = photo("1-salon") { Telecommande(Vue(clim = chauffe, climTexte = "21°, chauffe"), Actions()) }
    @Test fun eteint() = photo("2-salon-eteint") { Telecommande(Vue(lien = Lien.ETEINTE, teleAllumee = false, teleTexte = "Éteinte", volume = null, clim = chauffe, climTexte = "21°, chauffe"), Actions()) }
    @Test fun clim() = photo("3-salon-clim") { Telecommande(Vue(section = Section.CLIM, clim = chauffe, climTexte = "21°, chauffe"), Actions()) }
    @Test fun chambre() = photo("4-chambre") { Telecommande(Vue(piece = 1, lien = Lien.NON_RELIEE, teleAllumee = false, teleTexte = "À relier", climRelie = false, climTexte = "À relier"), Actions()) }
    @Test fun chambreNuit() = photo("5-chambre-nuit") { Telecommande(Vue(piece = 1, section = Section.CLIM, teleAllumee = true, clim = ClimVue(true, "2", 16, "18", true), climTexte = "16°, froid"), Actions()) }
    @Test fun ambiances() = photo("6-ambiances") { Telecommande(Vue(clim = chauffe, climTexte = "21°, chauffe"), Actions()); Tiroir(true, {}) { PanneauAmbiances("Salon", {}, {}, {}, {}) } }
    @Test fun applis() = photo("7-applis") { Telecommande(Vue(), Actions()); Tiroir(true, {}) { PanneauEntrees("Applis", "", listOf("KoalaTV", "Galerie", "Navigateur", "Musique", "Homebrew Channel", "Réglages").map { Lg.Entree(it, it, "") }, "KoalaTV", { null }) {} } }
    @Test fun reglagesClim() = photo("8-clim-reglages") { Telecommande(Vue(section = Section.CLIM, clim = chauffe), Actions()); Tiroir(true, {}) { PanneauClim("1", "0") { _, _ -> } } }
    @Test fun diagnostic() = photo("10-diagnostic") { Telecommande(Vue(), Actions()); Tiroir(true, {}) { PanneauEssai("Connexion habituelle : son oui, touche son non, touche Accueil non\nConnexion neuve : son oui, touche son non, touche Accueil non\nEnvoie maintenant le rapport.", {}, {}, {}) } }
    @Test fun reglages() = photo("9-reglages") { Telecommande(Vue(), Actions()); Tiroir(true, {}) { PanneauReglages("0.2.0", listOf(Triple("Salon", "OLED55G45LW", true), Triple("Chambre", "", false)), false, {}, {}, {}) } }

    @Test fun chaqueBoutonEnvoieLeBonOrdre() {
        val o = ArrayList<String>(); var section by mutableStateOf(Section.TELE); var temp by mutableStateOf(21)
        r.setContent { ZapTheme { Echelle { Telecommande(Vue(section = section, clim = chauffe.copy(temp = temp)), Actions(
            piece = { o += "piece$it" }, section = { section = it }, marche = { o += "marche" }, touche = { o += it }, son = { o += if (it) "son+" else "son-" }, lecture = { o += "lecture" },
            koalatv = { o += "koalatv" }, panneau = { o += it.name }, temperature = { temp = it; o += "t$it" }, nuit = { o += "nuit" })) } } }
        fun t(vararg n: String) = n.forEach { r.onNodeWithContentDescription(it).performClick(); r.waitForIdle() }
        t("Haut", "Bas", "Gauche", "Droite", "OK", "Son plus", "Son moins", "Chaîne suivante", "Chaîne précédente", "Retour", "Accueil de la télé", "Muet", "Lecture ou pause", "KoalaTV", "Sources", "Applis", "Clavier", "Ambiances", "Réglages", "Éteindre la télé", "Chambre")
        assertEquals(listOf("UP", "DOWN", "LEFT", "RIGHT", "ENTER", "son+", "son-", "CHANNELUP", "CHANNELDOWN", "BACK", "HOME", "MUTE", "lecture", "koalatv", "SOURCES", "APPLIS", "CLAVIER", "AMBIANCES", "REGLAGES", "marche", "piece1"), o)
        o.clear(); section = Section.CLIM; r.waitForIdle(); t("Plus chaud", "Moins chaud", "Mode nuit", "Éteindre la clim")
        assertEquals(listOf("t22", "t21", "nuit", "marche"), o)
    }

    @Test fun molette() { assertEquals(24, temperatureSous(0f, -1f)); assertEquals(16, temperatureSous(-1f, 1f)); assertEquals(32, temperatureSous(1f, 1f)); assertNull(temperatureSous(0f, 1f)) }
}
