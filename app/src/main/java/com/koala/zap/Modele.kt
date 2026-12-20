package com.koala.zap

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val PIECES = listOf("Salon", "Chambre")

class Modele(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("zap", 0)
    init { reprendreEssai() }
    val teles = PIECES.map { Tele(app, viewModelScope, it) }
    val clims = Clims(app, viewModelScope)

    var piece by mutableStateOf(prefs.getInt("piece", 0)); private set
    var section by mutableStateOf(Section.TELE)
    var panneau by mutableStateOf<Panneau?>(null)

    var trouvees by mutableStateOf<List<Appareil>?>(null); private set
    var recherche by mutableStateOf(false); private set
    var alerte by mutableStateOf(""); private set

    val tele get() = teles[piece]
    val clim get() = clims.de(PIECES[piece])

    /** La télé acceptée pendant l'essai 0.1 devient celle du salon, sans redemander l'accord. */
    private fun reprendreEssai() {
        if (prefs.contains("tele_Salon")) return
        val ips = prefs.all.filter { (k, v) -> k.startsWith("lg_") && (v as? String)?.isNotEmpty() == true }.keys.map { it.removePrefix("lg_") }
        if (ips.size == 1) prefs.edit().putString("tele_Salon", ips[0]).apply()
    }

    fun vue(): Vue {
        val t = tele; val c = clim; val s = c?.status
        val cv = if (s == null) null else ClimVue(
            s["t_power"] == "1", s["t_work_mode"] ?: "", s["t_temp"]?.toDoubleOrNull()?.toInt()?.coerceIn(16, 32) ?: 20,
            s["f_temp_in"]?.toDoubleOrNull()?.takeIf { it in 1.0..60.0 }?.toInt()?.toString(), c.puid in clims.nuits,
        )
        val texte = when {
            !clims.relie -> "À relier"
            cv == null -> clims.erreur.ifEmpty { if (clims.liste.isEmpty()) "Connexion…" else "Pas trouvée" }
            !cv.allumee -> "Éteinte"
            else -> "${cv.temp}°, " + when (cv.mode) { "1" -> "chauffe"; "2" -> "froid"; "3" -> "sec"; "0" -> "ventile"; else -> "auto" }
        }
        return Vue(piece, section, t.lien, t.allumee, t.affiche, t.appli == Tele.KOALATV, t.volume, t.muet, cv, clims.relie, texte)
    }

    val actions = Actions(
        piece = { piece = it; prefs.edit().putInt("piece", it).apply() },
        section = { section = it },
        marche = { if (section == Section.TELE) tele.marche() else clim?.let { c -> clims.envoyer(c.puid, mapOf("t_power" to if (c.status["t_power"] == "1") "0" else "1")) } },
        touche = { tele.touche(it) }, son = { tele.son(it) }, lecture = { tele.lecture() },
        koalatv = { tele.allumerPuisOuvrir(Tele.KOALATV) },
        panneau = { panneau = it },
        relierTele = { panneau = Panneau.RELIER; chercher() },
        temperature = { t -> clim?.let { clims.temperature(it.puid, t) } },
        nuit = { clim?.let { clims.nuit(it) } },
    )

    fun demarrer() { teles.forEach { it.demarrer() }; clims.demarrer() }
    fun arreter() { teles.forEach { it.arreter() }; clims.arreter() }

    fun chercher() {
        if (recherche) return
        recherche = true; alerte = ""; trouvees = null
        viewModelScope.launch {
            val r = runCatching { Recherche.chercher(getApplication()) }
            val l = r.getOrNull()
            trouvees = l?.filter { it.genre == Genre.LG }.orEmpty()
            alerte = if (r.isFailure) "La recherche a échoué" else if (l == null) "Connecte le téléphone au Wi-Fi de la maison" else if (trouvees!!.isEmpty()) "Aucune télé LG trouvée. Allume-la, puis cherche encore." else ""
            recherche = false
        }
    }

    fun relier(a: Appareil) { tele.relier(a); panneau = null; section = Section.TELE }

    fun ambianceFilm() { panneau = null; section = Section.TELE; tele.allumerPuisOuvrir(Tele.KOALATV) }

    fun toutEteindre(pieces: List<Int>) {
        panneau = null
        for (i in pieces) {
            teles[i].eteindre()
            clims.de(PIECES[i])?.let { c -> if (c.status["t_power"] == "1") clims.envoyer(c.puid, mapOf("t_power" to "0")) }
        }
    }

    /** Coucher : la télé de la pièce s'éteint, la clim passe en mode nuit. */
    fun ambianceNuit() {
        panneau = null; tele.eteindre()
        viewModelScope.launch { delay(300); clim?.let { if (it.puid !in clims.nuits) clims.nuit(it) } }
    }

    fun rapport() = buildString {
        appendLine("Koalazap ${BuildConfig.VERSION_NAME}, ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        teles.forEach { t -> appendLine("${t.piece} : ${t.nom} ${t.lien}, affiche ${t.appli}, son ${t.volume}, ${t.applis.size} applis, prises ${t.entrees.joinToString { it.id.substringAfterLast('.') + "=" + it.nom }}") }
        appendLine("Clims : ${clims.liste.joinToString { it.name + " " + it.status.filterKeys { k -> k in setOf("t_power", "t_temp", "t_work_mode", "t_fan_speed", "f_temp_in") } }}")
        appendLine(); appendLine(Journal.texte()); appendLine(); appendLine("Recherche : " + Recherche.bilan)
    }

    override fun onCleared() = arreter()
}
