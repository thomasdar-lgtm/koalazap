package com.koala.zap

/** Vérifie que la télé réagit vraiment aux ordres, en relisant son état après chacun : un « accepté » ne prouve rien. */
object Diagnostic {
    private const val KOALATV = "com.koala.tv"
    private fun attendre(ms: Long, ok: () -> Boolean): Boolean {
        val fin = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < fin) { if (runCatching(ok).getOrDefault(false)) return true; Thread.sleep(250) }
        return false
    }

    /** Appels bloquants. Renvoie, pour chaque essai, son nom et si la télé a réagi. */
    fun mesurer(l: Lg, nom: String, noter: (String) -> Unit): List<Pair<String, Boolean>> {
        val r = ArrayList<Pair<String, Boolean>>()
        fun essai(quoi: String, f: () -> Boolean) {
            val ok = runCatching(f).getOrElse { noter("diagnostic $nom, $quoi : ${it.message}"); false }
            noter("diagnostic $nom, $quoi : ${if (ok) "la télé réagit" else "aucun effet"}"); r += quoi to ok
        }
        fun son(quoi: String, plus: () -> Unit, moins: () -> Unit) = essai(quoi) {
            val avant = l.volume(); plus()
            val ok = attendre(2500) { l.volume() != avant }
            noter("diagnostic $nom, $quoi : $avant puis ${l.volume()}")
            if (ok) runCatching(moins); ok
        }
        son("son", { l.demander("audio/volumeUp") }, { l.demander("audio/volumeDown") })
        Thread.sleep(600)
        son("touche son", { l.touche("VOLUMEUP") }, { l.touche("VOLUMEDOWN") })
        essai("touche Accueil") {
            l.ouvrirAppli(KOALATV)
            if (!attendre(10000) { l.affiche() == KOALATV }) { noter("diagnostic $nom : KoalaTV ne s'ouvre pas, affiché ${l.affiche()}"); return@essai false }
            Thread.sleep(2500); l.touche("HOME")
            attendre(5000) { l.affiche() != KOALATV }.also { noter("diagnostic $nom : après Accueil, affiché ${l.affiche()}") }
        }
        return r
    }
}
