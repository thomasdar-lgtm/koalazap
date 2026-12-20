package com.koala.zap

import androidx.compose.runtime.Composable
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
    private val lg = Appareil("192.168.1.20", Genre.LG, "LG webOS TV", "LG Electronics", "OLED55G5", setOf(3000, 3001))
    private val box = Appareil("192.168.1.21", Genre.BOX, "Xiaomi TV Box", "", "MiTV", setOf(6466))
    private val autre = Appareil("192.168.1.22", Genre.AUTRE, "Télé chambre", "Samsung", "UE50", setOf(8001))
    private fun photo(n: String, c: @Composable () -> Unit) { r.setContent { ZapTheme { c() } }; r.waitForIdle(); r.onRoot().captureRoboImage("build/captures/$n.png") }

    @Test fun depart() = photo("1-depart") { Accueil(null, false, "", { false }, {}, {}, {}) }
    @Test fun trouves() = photo("2-trouves") { Accueil(listOf(lg, box, autre), false, "", { it == lg }, {}, {}, {}) }
    @Test fun code() {
        var recu = ""
        r.setContent { ZapTheme { Connexion(Ecran.Connexion(box, "Recopie le code affiché par la box", code = true), { recu = it }, {}, {}) } }
        r.onNode(hasSetTextAction()).performTextInput("a1b2c3z9"); r.onNodeWithText("Valider").performClick()
        r.onRoot().captureRoboImage("build/captures/3-code.png"); assertEquals("A1B2C3", recu)
    }
    @Test fun son() = photo("4-son") { Test(lg, 0, ETAPES_LG, "Volume 12 puis 13", { _, _ -> }, {}, {}) }
    @Test fun fleches() = photo("5-fleches") { Test(lg, 2, ETAPES_LG, "Envoyé : OK", { _, _ -> }, {}, {}) }
    @Test fun fin() = photo("6-fin") { Fin(lg, listOf("Le son" to Verdict.OUI, "Les flèches" to Verdict.NON, "Ce qui est affiché" to null), {}, {}) }
}
