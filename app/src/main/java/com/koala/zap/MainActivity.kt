package com.koala.zap

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val m: EssaiModele by viewModels()

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            ZapTheme {
                if (m.ecran != Ecran.Accueil) BackHandler { m.quitter() }
                when (val e = m.ecran) {
                    Ecran.Accueil -> Accueil(m.appareils, m.recherche, m.alerte, m::teste, m::chercher, m::connecter, ::envoyer)
                    is Ecran.Connexion -> Connexion(e, { m.code(e.a, it) }, { m.connecter(e.a) }, m::quitter)
                    is Ecran.Test -> Test(e.a, e.n, m.etapes(e.a), m.retour, { x, l -> m.agir(e.a, m.etapes(e.a)[e.n], x, l) }, { m.repondre(e.a, e.n, it) }, m::quitter)
                    is Ecran.Fin -> Fin(e.a, m.resultats(e.a), m::quitter, ::envoyer)
                }
            }
        }
    }

    private fun envoyer() = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.rapport()), "Envoyer le rapport"))
}
