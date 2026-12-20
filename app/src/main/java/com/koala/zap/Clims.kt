package com.koala.zap

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val MODES = listOf("1" to "Chauffage", "2" to "Froid", "4" to "Auto", "3" to "Sec", "0" to "Ventilation")
val VITESSES = listOf("0" to "Auto", "5" to "1", "6" to "2", "7" to "3", "8" to "4", "9" to "5")

/** Les clims Hisense, par le même service que Koalair. */
class Clims(private val ctx: Context, private val scope: CoroutineScope) {
    private val session = Session(ctx)
    private val prefs = ctx.getSharedPreferences("zap", Context.MODE_PRIVATE)
    var relie by mutableStateOf(session.loggedIn); private set
    var liste by mutableStateOf<List<Device>>(emptyList()); private set
    var occupe by mutableStateOf(false); private set
    var erreur by mutableStateOf("")
    /** Clims en mode nuit lancé depuis Koalazap. */
    var nuits by mutableStateOf(prefs.getStringSet("nuits", emptySet())!!.toSet()); private set

    /** Réglages envoyés que le serveur n'a pas encore pris en compte : affichés tout de suite, 20 s au plus. */
    private val attente = HashMap<String, HashMap<String, Pair<String, Long>>>()
    private var relecture: Job? = null
    private var envoiTemp: Job? = null
    private var boucle: Job? = null

    /** La clim d'une pièce, reconnue à son nom dans ConnectLife. */
    fun de(piece: String) = liste.find { it.name.contains(piece, true) } ?: liste.singleOrNull()?.takeIf { piece == "Salon" && !it.name.contains("chambre", true) }

    fun connecter(mail: String, mdp: String, fini: () -> Unit) {
        occupe = true; erreur = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { session.login(mail, mdp) } }
            occupe = false
            r.onSuccess { relie = true; fini(); demarrer() }.onFailure { erreur = it.message ?: "Connexion impossible" }
        }
    }

    fun deconnecter() { arreter(); session.logout(); relie = false; liste = emptyList() }

    fun demarrer() {
        if (!relie || boucle?.isActive == true) return
        boucle = scope.launch { while (isActive) { lire(); delay(45_000) } }
    }
    fun arreter() { boucle?.cancel(); boucle = null }

    private suspend fun lire() {
        val r = withContext(Dispatchers.IO) { runCatching { session.call { ConnectLife.devices(it) }.first } }
        r.onSuccess { l -> liste = l.map(::completer); erreur = "" }.onFailure { Journal.noter("Clims : ${it.message}"); if (liste.isEmpty()) erreur = "Clims injoignables" }
    }

    private fun completer(d: Device): Device {
        val p = attente[d.puid] ?: return d; val t = System.currentTimeMillis()
        p.entries.removeAll { (k, v) -> d.status[k] == v.first || t - v.second > 20_000 }
        return if (p.isEmpty()) d else d.copy(status = d.status + p.mapValues { it.value.first })
    }

    private fun relireDans(ms: Long) { relecture?.cancel(); relecture = scope.launch { delay(ms); lire() } }
    private fun montrer(id: String, p: Map<String, String>) { liste = liste.map { if (it.puid == id) it.copy(status = it.status + p) else it } }

    fun envoyer(id: String, p: Map<String, String>) {
        val t = System.currentTimeMillis(); val a = attente.getOrPut(id) { HashMap() }
        p.forEach { (k, v) -> a[k] = v to t }; montrer(id, p)
        if (p["t_power"] == "0") noterNuit(id, false)
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { session.call { ConnectLife.setProperties(it, id, p) } } }
            r.onSuccess { relireDans(4000) }.onFailure { e -> p.keys.forEach { a.remove(it) }; Journal.noter("Clim : ${e.message}"); erreur = "La clim n'a pas répondu"; lire() }
        }
    }

    /** On attend la fin des appuis avant d'envoyer la température. */
    fun temperature(id: String, t: Int) {
        val v = t.coerceIn(16, 32).toString(); montrer(id, mapOf("t_temp" to v))
        attente.getOrPut(id) { HashMap() }["t_temp"] = v to System.currentTimeMillis()
        envoiTemp?.cancel(); envoiTemp = scope.launch { delay(800); envoyer(id, mapOf("t_temp" to v)) }
    }

    private fun noterNuit(id: String, oui: Boolean) { nuits = if (oui) nuits + id else nuits - id; prefs.edit().putStringSet("nuits", nuits).apply() }

    /** Mode nuit de Thomas : 16 °C, vitesse basse, écran éteint. Un second appui remet les réglages d'avant. */
    fun nuit(d: Device) {
        if (d.puid in nuits) {
            noterNuit(d.puid, false)
            envoyer(d.puid, mapOf("t_temp" to prefs.getString("avant_temp_${d.puid}", "20")!!, "t_fan_speed" to prefs.getString("avant_vent_${d.puid}", "0")!!))
            scope.launch { delay(1500); envoyer(d.puid, mapOf("t_dimmer" to "1")) }
        } else {
            prefs.edit().putString("avant_temp_${d.puid}", d.status["t_temp"] ?: "20").putString("avant_vent_${d.puid}", d.status["t_fan_speed"] ?: "0").apply()
            envoyer(d.puid, mapOf("t_power" to "1", "t_sleep" to "0", "t_super" to "0", "t_fan_mute" to "0", "t_temp" to "16", "t_fan_speed" to "5"))
            noterNuit(d.puid, true)
            scope.launch { delay(1500); envoyer(d.puid, mapOf("t_dimmer" to "0")) }
        }
    }
}
