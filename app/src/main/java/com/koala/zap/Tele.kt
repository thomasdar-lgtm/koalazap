package com.koala.zap

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Journal technique, envoyé à Claude depuis les réglages. Ni clé, ni mot de passe, ni adresse matérielle. */
object Journal {
    private val lignes = ArrayDeque<String>()
    @Synchronized fun noter(t: String) {
        if (lignes.lastOrNull()?.substringAfter(' ') == t) return
        lignes.addLast(SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date()) + " " + t); if (lignes.size > 400) lignes.removeFirst()
    }
    @Synchronized fun texte() = lignes.joinToString("\n")
}

enum class Lien { NON_RELIEE, RECHERCHE, A_ACCEPTER, ETEINTE, RELIEE }

/** La télé d'une pièce : reste connectée tant que l'appli est à l'écran et suit ce qui s'y passe. */
@OptIn(ExperimentalCoroutinesApi::class)
class Tele(ctx: Context, private val scope: CoroutineScope, val piece: String) {
    private val prefs = ctx.getSharedPreferences("zap", Context.MODE_PRIVATE)
    private val fil = Dispatchers.IO.limitedParallelism(1)

    var ip by mutableStateOf(prefs.getString("tele_$piece", "")!!); private set
    var nom by mutableStateOf(prefs.getString("nom_$piece", "")!!); private set
    var lien by mutableStateOf(if (ip.isEmpty()) Lien.NON_RELIEE else Lien.RECHERCHE); private set
    var volume by mutableStateOf<Int?>(null); private set
    var muet by mutableStateOf(false); private set
    var appli by mutableStateOf(""); private set
    var applis by mutableStateOf<List<Lg.Entree>>(emptyList()); private set
    var entrees by mutableStateOf<List<Lg.Entree>>(emptyList()); private set
    var reveil by mutableStateOf(false); private set
    var erreur by mutableStateOf("")
    private var veille by mutableStateOf(false)

    private var lg: Lg? = null
    private var boucle: Job? = null
    private var arretDemande = 0L
    private var enPause = false

    val allumee get() = lien == Lien.RELIEE && !veille

    /** Nom lisible de ce qui est affiché. */
    val affiche: String get() = when {
        reveil -> "S'allume…"
        lien == Lien.NON_RELIEE -> "À relier"
        lien == Lien.A_ACCEPTER -> "À accepter"
        lien == Lien.RECHERCHE -> "Connexion…"
        !allumee -> "Éteinte"
        else -> nomAppli(appli)
    }

    private fun nomAppli(id: String) = entrees.find { it.id == id }?.nom ?: applis.find { it.id == id }?.nom ?: when {
        id == "com.webos.app.home" || id.isEmpty() -> "Accueil"
        id == "com.webos.app.livetv" -> "Télévision"
        id.startsWith("com.webos.app.hdmi") -> "HDMI " + id.last()
        id == KOALATV -> "KoalaTV"
        else -> id.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun nouvelle() = Lg(ip, prefs.getString("lg_$ip", "")!!, sansSignature = prefs.getBoolean("sans_$ip", false))

    /** Associe une télé à la pièce ; elle demande l'accord à l'écran la première fois. */
    fun relier(a: Appareil) {
        arreter()
        ip = a.ip; nom = a.modele.ifEmpty { a.nom }
        prefs.edit().putString("tele_$piece", ip).putString("nom_$piece", nom).apply()
        Journal.noter("$piece : relie ${a.nom} ${a.modele}")
        demarrer()
    }

    fun oublier() {
        arreter()
        prefs.edit().remove("tele_$piece").remove("nom_$piece").remove("lg_$ip").apply()
        ip = ""; nom = ""; lien = Lien.NON_RELIEE
    }

    fun demarrer() {
        if (ip.isEmpty() || boucle?.isActive == true) return
        if (lien == Lien.NON_RELIEE) lien = Lien.RECHERCHE
        boucle = scope.launch {
            while (isActive) {
                if (lg?.ouverte != true) {
                    val r = withContext(Dispatchers.IO) { runCatching { connecter() } }
                    r.onFailure {
                        Journal.noter("$piece : ${it.message}")
                        if (!isActive) return@launch
                        lien = Lien.ETEINTE; volume = null
                    }
                }
                delay(if (reveil) 1500 else 4000)
            }
        }
    }

    fun arreter() {
        boucle?.cancel(); boucle = null
        val a = lg; lg = null
        scope.launch(Dispatchers.IO) { a?.close() }
    }

    private fun connecter() {
        val l = nouvelle(); val adr = ip
        val cle = try { l.connecter(surDemande = { scope.launch(Dispatchers.Main) { lien = Lien.A_ACCEPTER } }) } catch (e: Exception) { l.close(); throw e }
        prefs.edit().putString("lg_$adr", cle).putBoolean("sans_$adr", l.sansSignature).apply()
        lg = l
        l.noter = { Journal.noter("$piece : $it") }
        Journal.noter("$piece : connectée par ${l.adresseJointe.substringBefore("//")}, ${if (l.sansSignature) "sans signature" else "signée"}")
        l.surCoupure = { scope.launch(Dispatchers.Main) { if (lg === l) { lien = Lien.ETEINTE; volume = null } } }
        scope.launch(Dispatchers.Main) { veille = false; lien = Lien.RELIEE; erreur = "" }
        l.suivre("com.webos.service.tvpower/power/getPowerState") { p ->
            val e = p.optString("state")
            if (e.isNotEmpty()) scope.launch(Dispatchers.Main) {
                Journal.noter("$piece : état $e")
                veille = e in setOf("Active Standby", "Suspend", "Power Off")
                if (!veille && System.currentTimeMillis() - arretDemande > 8000) reveil = false
            }
        }
        l.suivre("com.webos.applicationManager/getForegroundAppInfo") { p ->
            val id = p.optString("appId")
            scope.launch(Dispatchers.Main) { appli = id; if (id.isNotEmpty() && System.currentTimeMillis() - arretDemande > 8000) { veille = false; reveil = false } }
        }
        l.suivre("audio/getVolume") { p ->
            val v = p.optJSONObject("volumeStatus") ?: p
            scope.launch(Dispatchers.Main) { if (v.has("volume")) volume = v.optInt("volume"); muet = v.optBoolean("muteStatus", v.optBoolean("muted", false)) }
        }
        runCatching { l.sortieSon() }.onSuccess { Journal.noter("$piece : sortie du son $it") }.onFailure { Journal.noter("$piece : sortie du son, ${it.message}") }
        runCatching { l.adresses() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { prefs.edit().putString("mac_$adr", it.joinToString(",")).apply() }
        runCatching { l.entrees() }.onSuccess { r -> scope.launch(Dispatchers.Main) { entrees = r } }.onFailure { Journal.noter("$piece : prises, ${it.message}") }
        runCatching { l.applis() }.onSuccess { r -> scope.launch(Dispatchers.Main) { applis = r } }.onFailure { Journal.noter("$piece : applis, ${it.message}") }
    }

    /** Les ordres partent dans l'ordre des appuis. */
    private fun ordre(nom: String, f: (Lg) -> Unit) {
        scope.launch(fil) {
            val l = lg
            if (l == null || !l.ouverte) { Journal.noter("$piece : $nom ignoré, télé pas connectée"); return@launch }
            Journal.noter("$piece : envoi $nom")
            runCatching { f(l) }.onFailure { e -> Journal.noter("$piece : $nom, ${e.message}"); scope.launch(Dispatchers.Main) { erreur = "La télé n'a pas accepté : $nom" } }
        }
    }

    fun touche(t: String) = ordre(t) { it.touche(t) }
    fun son(plus: Boolean) = ordre("son") { it.lancer(if (plus) "audio/volumeUp" else "audio/volumeDown") }
    fun lecture() { enPause = !enPause; touche(if (enPause) "PAUSE" else "PLAY") }
    /** Oublie la clé donnée par la télé et redemande son accord, comme une première fois. */
    fun reassocier() {
        Journal.noter("$piece : nouvelle association, ancienne clé oubliée")
        arreter(); prefs.edit().remove("lg_$ip").apply(); lien = Lien.RECHERCHE; demarrer()
    }

    var diagnostic by mutableStateOf(""); private set
    private var enDiagnostic = false

    /** Deux mesures : la connexion habituelle, puis une connexion neuve faite comme dans l'essai du 20 décembre. */
    fun diagnostiquer() {
        if (enDiagnostic) return
        val l = lg?.takeIf { it.ouverte } ?: run { diagnostic = "Allume d'abord la télé et attends que Koalazap soit connectée."; return }
        enDiagnostic = true; diagnostic = "Diagnostic en cours, environ 30 secondes. Ne touche à rien."
        val note = { t: String -> Journal.noter("$piece : $t") }
        scope.launch {
            val texte = try {
                withContext(Dispatchers.IO) {
                    val a = Diagnostic.mesurer(l, "habituel", note)
                    withContext(Dispatchers.Main) { arreter() }
                    Thread.sleep(1500)
                    val n = Lg(ip, prefs.getString("lg_$ip", "")!!); n.noter = note
                    val b = try { n.connecter(); Diagnostic.mesurer(n, "neuf", note) } finally { n.close() }
                    fun ligne(t: String, r: List<Pair<String, Boolean>>) = t + " : " + r.joinToString { (q, ok) -> q + if (ok) " oui" else " non" }
                    ligne("Connexion habituelle", a) + "\n" + ligne("Connexion neuve", b)
                }
            } catch (e: Exception) { note("diagnostic interrompu, ${e.message}"); "Diagnostic interrompu : ${e.message}" }
            diagnostic = "$texte\nEnvoie maintenant le rapport."; enDiagnostic = false
            demarrer()
        }
    }
    fun ouvrir(id: String) = ordre("ouvrir $id") { it.ouvrirAppli(id) }
    fun ecrire(t: String) = ordre("clavier") { it.ecrire(t) }
    suspend fun image(url: String) = withContext(Dispatchers.IO) { runCatching { lg?.image(url) }.getOrNull() }

    fun marche() { if (allumee) eteindre() else allumer() }

    fun eteindre() {
        if (!allumee) return
        arretDemande = System.currentTimeMillis()
        ordre("éteindre") { it.lancer("system/turnOff") }
        veille = true; reveil = false
    }

    fun allumer() {
        if (allumee || ip.isEmpty()) return
        val macs = prefs.getString("mac_$ip", "")!!.split(",").filter { it.isNotEmpty() }
        if (macs.isEmpty()) { erreur = "Allume-la une fois avec sa télécommande"; return }
        arretDemande = 0; reveil = true
        scope.launch(Dispatchers.IO) {
            repeat(6) { if (reveil) { runCatching { Lg.reveiller(macs, listOf(ip, ip.substringBeforeLast('.') + ".255")) }; delay(3000) } }
            delay(8000)
            withContext(Dispatchers.Main) { if (reveil) { reveil = false; erreur = "La télé ne s'est pas allumée" } }
        }
    }

    /** Ouvre une appli dès que la télé est prête, même si elle vient d'être allumée. */
    fun allumerPuisOuvrir(id: String) = scope.launch {
        if (!allumee) allumer()
        repeat(60) { if (allumee && appli.isNotEmpty()) { if (appli != id) ouvrir(id); return@launch }; delay(500) }
    }

    companion object { const val KOALATV = "com.koala.tv" }
}
