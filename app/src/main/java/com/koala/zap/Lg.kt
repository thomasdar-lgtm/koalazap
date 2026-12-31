package com.koala.zap

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext

/** Télé LG webOS, pilotée par le Wi-Fi de la maison. Appels bloquants : à lancer hors de l'écran principal. */
class Lg(private val ip: String, private var cle: String, private val portS: Int = 3001, private val port: Int = 3000, sansSignature: Boolean = false) : Closeable {
    /** Vrai si la télé refuse l'ancienne signature ; à retenir pour les connexions suivantes. */
    var sansSignature = sansSignature; private set
    private var ws: WebSocket? = null
    private var pointeur: WebSocket? = null
    private val attentes = ConcurrentHashMap<String, CompletableFuture<JSONObject>>()
    private val suivis = ConcurrentHashMap<String, (JSONObject) -> Unit>()
    private val numero = AtomicInteger()
    /** Appelé quand la télé coupe la connexion (extinction, Wi-Fi). */
    var surCoupure: () -> Unit = {}
    /** Pour le rapport : ce que la télé répond ou refuse. */
    var noter: (String) -> Unit = {}
    private val envois = ConcurrentHashMap<String, String>()
    var adresseJointe = ""; private set
    @Volatile var ouverte = false; private set

    /**
     * Connexion ; [surDemande] est appelé quand la télé affiche sa demande d'autorisation.
     * Renvoie la clé à garder pour ne plus avoir à confirmer.
     *
     * Depuis 2026, LG refuse l'ancienne signature commune aux applis non officielles : on se présente
     * alors sans elle. Il manque seulement le droit de changer les réglages d'image.
     */
    fun connecter(surDemande: () -> Unit = {}): String {
        if (!sansSignature) try { return associer(surDemande) } catch (e: IOException) {
            if (e.message?.contains("blacklisted certificate", true) != true) throw e
            sansSignature = true
        }
        return associer(surDemande)
    }

    private fun manifeste(): JSONObject {
        val p = JSONObject(LG_MANIFESTE)
        if (sansSignature) p.getJSONObject("manifest").let { m ->
            val tous = LinkedHashSet<String>()
            for (l in listOf(m.getJSONArray("permissions"), m.getJSONObject("signed").getJSONArray("permissions"))) for (i in 0 until l.length()) tous.add(l.getString(i))
            m.remove("signed"); m.remove("signatures"); m.put("permissions", JSONArray(tous.toList()))
        }
        if (cle.isNotEmpty()) p.put("client-key", cle)
        return p
    }

    private fun associer(surDemande: () -> Unit): String {
        close()
        val jointe = runCatching { ouvrir("wss://$ip:$portS") }.recoverCatching { ouvrir("ws://$ip:$port") }
            .getOrElse { throw IOException("La télé ne répond pas", it) }
        val fini = CompletableFuture<JSONObject>()
        attentes["register_0"] = fini; demande = surDemande
        jointe.send(JSONObject().put("type", "register").put("id", "register_0").put("payload", manifeste()).toString())
        try { cle = attendre(fini, 60, "La demande n'a pas été acceptée sur la télé").optString("client-key", cle) } finally { attentes.remove("register_0") }
        ouverte = true
        return cle
    }

    private var demande: () -> Unit = {}

    private fun ouvrir(url: String): WebSocket {
        val pret = CompletableFuture<WebSocket>()
        val w = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) { pret.complete(w) }
            override fun onMessage(w: WebSocket, t: String) = recevoir(JSONObject(t))
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) { pret.completeExceptionally(t); perdue(w) }
            override fun onClosing(w: WebSocket, c: Int, r: String) { w.close(1000, null); perdue(w) }
        })
        try { pret.get(7, TimeUnit.SECONDS) } catch (e: Exception) { w.cancel(); throw IOException(e.cause ?: e) }
        ws = w; adresseJointe = url
        return w
    }

    private fun perdue(w: WebSocket) {
        if (ws !== w) return
        ouverte = false
        attentes.values.forEach { it.completeExceptionally(IOException("Télé déconnectée")) }; attentes.clear(); suivis.clear()
        surCoupure()
    }

    private fun recevoir(m: JSONObject) {
        val id = m.optString("id"); val p = m.optJSONObject("payload") ?: JSONObject()
        envois.remove(id)?.let { u ->
            val ok = m.optString("type") == "response" && p.optBoolean("returnValue", true)
            noter(if (ok) "télé : $u accepté" else "télé : $u refusé, " + m.optString("error").ifEmpty { p.optString("errorText", p.toString().take(120)) })
            return
        }
        suivis[id]?.let { f -> if (m.optString("type") == "response" && p.optBoolean("returnValue", true)) runCatching { f(p) } else noter("télé : suivi refusé, " + m.optString("error").ifEmpty { p.optString("errorText") }); return }
        when (m.optString("type")) {
            "registered" -> attentes[id]?.complete(p)
            "response" -> if (id == "register_0") { if (p.optString("pairingType") == "PROMPT") demande() }
                else if (p.optBoolean("returnValue", true)) attentes[id]?.complete(p)
                else attentes[id]?.completeExceptionally(IOException(p.optString("errorText", "Refusé par la télé")))
            "error" -> attentes[id]?.completeExceptionally(IOException(m.optString("error", "Refusé par la télé")))
        }
    }

    private fun attendre(f: CompletableFuture<JSONObject>, s: Long, delai: String) = try { f.get(s, TimeUnit.SECONDS) }
        catch (e: TimeoutException) { throw IOException(delai) } catch (e: ExecutionException) { throw IOException(e.cause?.message ?: "Erreur", e.cause) }

    fun demander(adresse: String, p: JSONObject? = null): JSONObject {
        val w = ws ?: throw IOException("Télé déconnectée")
        val id = "zap_${numero.incrementAndGet()}"; val f = CompletableFuture<JSONObject>(); attentes[id] = f
        val m = JSONObject().put("type", "request").put("id", id).put("uri", "ssap://$adresse"); if (p != null) m.put("payload", p)
        if (!w.send(m.toString())) throw IOException("Télé déconnectée")
        try { return attendre(f, 6, "La télé n'a pas répondu") } finally { attentes.remove(id) }
    }

    /** Envoie sans attendre de réponse : pour les appuis répétés. */
    fun lancer(adresse: String, p: JSONObject? = null) {
        val id = "zap_${numero.incrementAndGet()}"
        val m = JSONObject().put("type", "request").put("id", id).put("uri", "ssap://$adresse"); if (p != null) m.put("payload", p)
        envois[id] = adresse
        if (ws?.send(m.toString()) != true) { envois.remove(id); throw IOException("Télé déconnectée") }
    }

    /** Reçoit l'état actuel, puis chaque changement. */
    fun suivre(adresse: String, f: (JSONObject) -> Unit) {
        val id = "suivi_${numero.incrementAndGet()}"; suivis[id] = f
        ws?.send(JSONObject().put("type", "subscribe").put("id", id).put("uri", "ssap://$adresse").toString())
    }

    data class Entree(val id: String, val nom: String, val icone: String)
    private fun liste(adresse: String, cle: String) = demander(adresse).optJSONArray(cle)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
    fun applis() = liste("com.webos.applicationManager/listLaunchPoints", "launchPoints").map { Entree(it.optString("id"), it.optString("title"), it.optString("icon")) }.filter { it.nom.isNotBlank() }.distinctBy { it.id }
    /** Prises de la télé : identifiant à afficher et nom donné par la télé. */
    fun entrees() = liste("tv/getExternalInputList", "devices").map { Entree(it.optString("appId"), it.optString("label").ifBlank { it.optString("id").replace("_", " ") }, it.optString("icon")) }
    fun ouvrirAppli(id: String) = lancer("system.launcher/launch", JSONObject().put("id", id))
    fun ecrire(t: String) = lancer("com.webos.service.ime/insertText", JSONObject().put("text", t).put("replace", 0))
    fun image(url: String): ByteArray? = client.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body?.bytes() else null }

    /** Touche de la vraie télécommande : UP, DOWN, LEFT, RIGHT, ENTER, BACK, HOME, VOLUMEUP… */
    fun touche(nom: String) {
        val m = "type:button\nname:$nom\n\n"
        if (pointeur?.send(m) == true) return
        val pret = CompletableFuture<WebSocket>()
        val adresse = demander("com.webos.service.networkinput/getPointerInputSocket").getString("socketPath")
        noter("touches : ouverture de " + adresse.substringBefore("/resources"))
        client.newWebSocket(Request.Builder().url(adresse).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) { pret.complete(w) }
            override fun onMessage(w: WebSocket, t: String) { noter("touches : la télé répond " + t.take(80)) }
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) { noter("touches : coupé, ${t.javaClass.simpleName} ${t.message}"); pret.completeExceptionally(t); if (pointeur === w) pointeur = null }
            override fun onClosing(w: WebSocket, c: Int, r: String) { noter("touches : fermé par la télé ($c $r)"); w.close(1000, null); if (pointeur === w) pointeur = null }
        })
        val w = try { pret.get(6, TimeUnit.SECONDS) } catch (e: Exception) { throw IOException("Touches refusées par la télé", e) }
        noter("touches : ouvert"); pointeur = w; w.send(m)
    }

    /** Essais : socket des touches rouvert à chaque appui, ou en non chiffré (port 3000). */
    fun toucheEssai(nom: String, claire: Boolean) {
        var adresse = demander("com.webos.service.networkinput/getPointerInputSocket").getString("socketPath")
        if (claire) adresse = adresse.replace("wss://", "ws://").replace(":$portS/", ":$port/")
        noter("essai : ouverture de " + adresse.substringBefore("/resources"))
        val pret = CompletableFuture<WebSocket>()
        client.newWebSocket(Request.Builder().url(adresse).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) { pret.complete(w) }
            override fun onMessage(w: WebSocket, t: String) { noter("essai : la télé répond " + t.take(80)) }
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) { noter("essai : coupé, ${t.javaClass.simpleName} ${t.message}"); pret.completeExceptionally(t) }
            override fun onClosing(w: WebSocket, c: Int, r: String) { noter("essai : fermé par la télé ($c $r)"); w.close(1000, null) }
        })
        val w = try { pret.get(6, TimeUnit.SECONDS) } catch (e: Exception) { throw IOException("Touches refusées par la télé", e) }
        noter("essai : ouvert, envoi $nom"); w.send("type:button\nname:$nom\n\n"); Thread.sleep(800); w.close(1000, null)
    }

    /** Appli ou prise affichée, par exemple com.webos.app.hdmi1. */
    fun affiche(): String = demander("com.webos.applicationManager/getForegroundAppInfo").optString("appId")
    fun sortieSon(): String = demander("com.webos.service.apiadapter/audio/getSoundOutput").optString("soundOutput")
    fun volume(): String = demander("audio/getVolume").let { r -> (r.optJSONObject("volumeStatus") ?: r).let { if (it.has("volume")) it.get("volume").toString() else "inconnu" } }
    fun modele(): String = demander("system/getSystemInfo").optString("modelName")
    fun prises(): String = demander("tv/getExternalInputList").optJSONArray("devices")?.let { a -> (0 until a.length()).joinToString { i -> a.getJSONObject(i).let { it.optString("appId").substringAfterLast('.') + "=" + it.optString("label") } } } ?: ""

    /** Adresses matérielles, nécessaires pour rallumer la télé. */
    fun adresses(): List<String> = demander("com.webos.service.connectionmanager/getinfo").let { r ->
        listOf("wiredInfo", "wifiInfo").mapNotNull { r.optJSONObject(it)?.optString("macAddress")?.takeIf { m -> m.isNotEmpty() } }
    }

    override fun close() {
        ouverte = false
        val a = ws; ws = null; a?.close(1000, null); pointeur?.close(1000, null); pointeur = null
    }

    companion object {
        private val client: OkHttpClient by lazy {
            val c = SSLContext.getInstance("TLS").apply { init(null, arrayOf(ToutAccepter), SecureRandom()) }
            OkHttpClient.Builder().sslSocketFactory(c.socketFactory, ToutAccepter).hostnameVerifier { _, _ -> true }
                .connectTimeout(5, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build()
        }

        fun paquetReveil(mac: String): ByteArray {
            val m = mac.split(":", "-").map { it.toInt(16).toByte() }.toByteArray(); require(m.size == 6)
            return ByteArray(6) { -1 } + (1..16).fold(ByteArray(0)) { a, _ -> a + m }
        }

        fun reveiller(macs: List<String>, cibles: List<String>) = DatagramSocket().use { s ->
            s.broadcast = true
            repeat(3) {
                for (m in macs) for (c in cibles + "255.255.255.255") runCatching { paquetReveil(m).let { s.send(DatagramPacket(it, it.size, InetAddress.getByName(c), 9)) } }
                Thread.sleep(150)
            }
        }
    }
}
