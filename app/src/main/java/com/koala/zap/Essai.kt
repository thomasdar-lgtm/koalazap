package com.koala.zap

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Verdict { OUI, NON, PASSE }

/** Une chose à vérifier. Les [boutons] agissent sur l'appareil ; Thomas répond ensuite à la [question]. */
data class Etape(val id: String, val titre: String, val consigne: String, val question: String, val boutons: List<Pair<String, String>>)

val ETAPES_LG = listOf(
    Etape("volume1", "Le son", "Mets un programme avec du son, puis essaie.", "Le son change ?", listOf("Son −" to "v1-", "Son +" to "v1+")),
    Etape("volume2", "Le son, autre méthode", "Même essai, par un autre chemin.", "Le son change ?", listOf("Son −" to "v2-", "Son +" to "v2+")),
    Etape("fleches", "Les flèches", "Ouvre l'accueil, puis déplace-toi.", "La télé suit bien ?", listOf("Accueil" to "HOME", "←" to "LEFT", "↑" to "UP", "↓" to "DOWN", "→" to "RIGHT", "OK" to "ENTER", "Retour" to "BACK")),
    Etape("source", "Ce qui est affiché", "Avec ta télécommande, affiche la box puis touche Lire. Ouvre ensuite KoalaTV sur la télé et touche Lire encore.", "Les deux lectures sont différentes ?", listOf("Lire" to "lire")),
    Etape("marche", "Éteindre et allumer", "Éteins, attends 20 secondes, puis allume.", "La télé s'est rallumée ?", listOf("Éteindre" to "eteindre", "Allumer" to "allumer")),
)
val ETAPES_BOX = listOf(
    Etape("fleches", "Les flèches", "Affiche la box sur la télé, puis déplace-toi.", "La box suit bien ?", listOf("Accueil" to "3", "←" to "21", "↑" to "19", "↓" to "20", "→" to "22", "OK" to "23", "Retour" to "4")),
    Etape("koalatv", "Ouvrir KoalaTV", "Reviens d'abord à l'accueil de la box.", "KoalaTV s'est ouverte ?", listOf("Accueil" to "3", "Ouvrir KoalaTV" to "koalatv")),
    Etape("marche", "Veille et réveil", "Mets la box en veille, attends 20 secondes, puis réveille-la.", "Elle a fait les deux ?", listOf("Veille / réveil" to "veille")),
)

sealed interface Ecran {
    data object Accueil : Ecran
    data class Connexion(val a: Appareil, val etat: String, val code: Boolean = false, val erreur: Boolean = false) : Ecran
    data class Test(val a: Appareil, val n: Int) : Ecran
    data class Fin(val a: Appareil) : Ecran
}

class EssaiModele(app: Application) : AndroidViewModel(app) {
    var ecran by mutableStateOf<Ecran>(Ecran.Accueil)
    var appareils by mutableStateOf<List<Appareil>?>(null)
    var recherche by mutableStateOf(false)
    var alerte by mutableStateOf("")
    /** Dernière réponse de l'appareil, affichée sous les boutons. */
    var retour by mutableStateOf("")
    var verdicts by mutableStateOf(mapOf<String, Map<String, Verdict>>())
    private val notes = LinkedHashMap<String, MutableList<String>>()

    private val prefs = app.getSharedPreferences("zap", 0)
    private var lg: Lg? = null
    private var box: Box? = null
    private var appairage: Appairage? = null
    private val identite by lazy { Identite.charger(File(app.filesDir, "identite.p12")) }

    fun etapes(a: Appareil) = if (a.genre == Genre.LG) ETAPES_LG else ETAPES_BOX
    private fun cle(a: Appareil) = "${a.nom} ${a.ip}"
    private fun noter(a: Appareil, t: String) { synchronized(notes) { notes.getOrPut(cle(a)) { ArrayList() }.add(SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date()) + " " + t) } }

    fun chercher() {
        if (recherche) return
        recherche = true; alerte = ""
        viewModelScope.launch {
            val r = runCatching { Recherche.chercher(getApplication()) }
            alerte = if (r.isFailure) "La recherche a échoué : ${r.exceptionOrNull()?.message}" else if (r.getOrNull() == null) "Connecte le téléphone au Wi-Fi de la maison" else if (r.getOrNull()!!.isEmpty()) "Aucune télé trouvée. Vérifie qu'elles sont allumées et sur le même Wi-Fi." else ""
            r.getOrNull()?.let { n -> appareils = (n + appareils.orEmpty().filter { v -> n.none { it.ip == v.ip } }).sortedBy { it.genre } }
            recherche = false
        }
    }

    fun quitter() {
        val (l, b, p) = Triple(lg, box, appairage); lg = null; box = null; appairage = null
        viewModelScope.launch(Dispatchers.IO) { l?.close(); b?.close(); p?.close() }
        ecran = Ecran.Accueil
    }

    fun connecter(a: Appareil) {
        ecran = Ecran.Connexion(a, "Connexion…"); retour = ""
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (a.genre == Genre.LG) {
                    val l = tele(a); lg = l
                    val k = l.connecter(surDemande = { viewModelScope.launch { poser(a, "Accepte la demande qui s'affiche sur la télé") } })
                    prefs.edit().putString("lg_${a.ip}", k).putBoolean("sans_${a.ip}", l.sansSignature).apply(); noter(a, if (l.sansSignature) "Association sans signature" else "Association classique")
                    runCatching { l.adresses() }.onSuccess { if (it.isNotEmpty()) prefs.edit().putString("mac_${a.ip}", it.joinToString(",")).apply(); noter(a, "Adresses pour le réveil : ${it.size}") }.onFailure { noter(a, "Adresses pour le réveil : ${it.message}") }
                    noter(a, "Connectée. Modèle " + lu { l.modele() }); noter(a, "Sortie son : " + lu { l.sortieSon() } + ", volume " + lu { l.volume() }); noter(a, "Prises : " + lu { l.prises() })
                    si(a) { Ecran.Test(a, 0) }
                } else relierBox(a, false)
            } catch (e: Exception) {
                noter(a, "Connexion impossible : ${e.message}")
                si(a) { Ecran.Connexion(a, clair(e), erreur = true) }
            }
        }
    }

    private suspend fun relierBox(a: Appareil, deja: Boolean) {
        val b = Box(a.ip, identite)
        val r = runCatching { b.connecter() }
        if (r.isSuccess) { box = b; noter(a, "Connectée. ${b.modele}, appli ${b.appli.ifEmpty { "inconnue" }}"); si(a) { Ecran.Test(a, 0) }; return }
        b.close()
        if (deja) throw r.exceptionOrNull()!!
        poser(a, "La box prépare un code…")
        val p = Appairage(a.ip, identite); appairage = p; p.demarrer()
        si(a) { Ecran.Connexion(a, "Recopie le code affiché par la box", code = true) }
    }

    fun code(a: Appareil, c: String) {
        ecran = Ecran.Connexion(a, "Vérification…")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                appairage?.terminer(c); appairage?.close(); appairage = null; noter(a, "Code accepté")
                delay(1000); relierBox(a, true)
            } catch (e: Exception) {
                appairage?.close(); appairage = null; noter(a, "Code : ${e.message}")
                si(a) { Ecran.Connexion(a, if (e is CodeFaux) "Code incorrect, on recommence avec un nouveau code" else clair(e), erreur = true) }
            }
        }
    }

    private suspend fun poser(a: Appareil, t: String) = si(a) { Ecran.Connexion(a, t) }
    /** Change d'écran seulement si on est toujours sur cet appareil. */
    private suspend fun si(a: Appareil, e: () -> Ecran) = withContext(Dispatchers.Main) { if ((ecran as? Ecran.Connexion)?.a == a) ecran = e() }
    /** Le détail technique reste dans le rapport. */
    private fun clair(e: Throwable) = when (e) {
        is java.net.SocketException, is java.net.SocketTimeoutException, is java.net.UnknownHostException, is java.io.EOFException, is javax.net.ssl.SSLException -> "L'appareil ne répond pas. Vérifie qu'il est allumé."
        else -> e.message ?: "Échec"
    }

    private fun lu(f: () -> String) = runCatching(f).getOrElse { "illisible (${it.message})" }.ifEmpty { "vide" }

    private fun tele(a: Appareil) = Lg(a.ip, prefs.getString("lg_${a.ip}", "")!!, sansSignature = prefs.getBoolean("sans_${a.ip}", false))

    private suspend fun lgOuverte(a: Appareil): Lg = lg?.takeIf { it.ouverte } ?: tele(a).also { it.connecter(surDemande = {}); lg = it }

    fun agir(a: Appareil, e: Etape, action: String, libelle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val t = try {
                if (a.genre == Genre.LG) when (action) {
                    "v1-", "v1+" -> { val l = lgOuverte(a); val v = lu { l.volume() }; l.demander(if (action == "v1+") "audio/volumeUp" else "audio/volumeDown"); delay(300); "Volume $v puis " + lu { l.volume() } }
                    "v2-", "v2+" -> { val l = lgOuverte(a); l.touche(if (action == "v2+") "VOLUMEUP" else "VOLUMEDOWN"); delay(300); "Volume affiché : " + lu { l.volume() } }
                    "lire" -> "Affiché : " + lgOuverte(a).affiche().ifEmpty { "rien" }
                    "eteindre" -> { lgOuverte(a).demander("system/turnOff"); "Extinction demandée" }
                    "allumer" -> {
                        val m = prefs.getString("mac_${a.ip}", "")!!.split(",").filter { it.isNotEmpty() }
                        if (m.isEmpty()) "Adresse de la télé inconnue" else { Lg.reveiller(m, listOf(a.ip, a.ip.substringBeforeLast('.') + ".255")); "Réveil envoyé, la télé met quelques secondes" }
                    }
                    else -> { lgOuverte(a).touche(action); "Envoyé : $libelle" }
                } else {
                    val b = box?.takeIf { it.ouverte } ?: Box(a.ip, identite).also { it.connecter(); box = it }
                    when (action) { "koalatv" -> b.ouvrirAppli("com.koala.tv"); "veille" -> b.touche(Touche.MARCHE); else -> b.touche(action.toInt()) }
                    delay(if (action == "koalatv") 2500 else 500)
                    "Envoyé : $libelle. Appli affichée : ${b.appli.ifEmpty { "inconnue" }}, " + if (b.allumee) "allumée" else "en veille"
                }
            } catch (x: Exception) { noter(a, "Détail : ${x.message}"); "Échec : ${clair(x)}" }
            noter(a, "${e.titre} > $libelle : $t")
            withContext(Dispatchers.Main) { retour = t }
        }
    }

    fun repondre(a: Appareil, n: Int, v: Verdict) {
        val e = etapes(a)[n]
        verdicts = verdicts + (cle(a) to (verdicts[cle(a)].orEmpty() + (e.id to v)))
        noter(a, "${e.titre} : réponse $v")
        retour = ""
        // Inutile d'essayer la 2e méthode pour le son si la 1re marche
        val suite = if (e.id == "volume1" && v == Verdict.OUI) n + 2 else n + 1
        ecran = if (suite < etapes(a).size) Ecran.Test(a, suite) else Ecran.Fin(a)
    }

    fun resultats(a: Appareil) = etapes(a).map { it.titre to verdicts[cle(a)]?.get(it.id) }
    fun teste(a: Appareil) = verdicts.containsKey(cle(a))

    /** Compte rendu à envoyer à Claude. Ni clé, ni adresse matérielle. */
    fun rapport() = buildString {
        appendLine("Essai Koalazap ${BuildConfig.VERSION_NAME}, ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appareils.orEmpty().forEach { a ->
            appendLine(); appendLine("## ${a.nom} (${a.genre}) ${a.marque} ${a.modele} portes ${a.ports.joinToString(" ")}")
            if (teste(a)) resultats(a).forEach { (t, v) -> appendLine("- $t : ${v ?: "non testé"}") }
            synchronized(notes) { notes[cle(a)]?.takeLast(60)?.forEach { appendLine("  $it") } }
        }
        appendLine(); appendLine("## Recherche"); appendLine(Recherche.bilan)
    }

    override fun onCleared() { val l = lg; val b = box; Thread { l?.close(); b?.close() }.start() }
}
