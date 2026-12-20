package com.koala.zap

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

enum class Genre { LG, BOX, AUTRE }

data class Appareil(val ip: String, val genre: Genre, val nom: String, val marque: String, val modele: String, val ports: Set<Int>)

/** Trouve les télés et les box du Wi-Fi : annonces du réseau, puis essai des portes connues. */
object Recherche {
    private val PORTES = listOf(3000, 3001, 6466, 8001, 8002, 1925, 1926, 55000, 8009)

    private class Fiche { var nom = ""; var marque = ""; var modele = ""; val ports = HashSet<Int>(); var box = false; var lg = false }

    private fun adresseLocale(c: Context): String? {
        val cm = c.getSystemService(ConnectivityManager::class.java)
        val wifi = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.let { k -> k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !k.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } == true } ?: return null
        return cm.getLinkProperties(wifi)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
    }

    /** Renvoie null si le téléphone n'est pas en Wi-Fi. */
    suspend fun chercher(c: Context): List<Appareil>? = withContext(Dispatchers.IO) {
        val moi = adresseLocale(c) ?: return@withContext null
        val f = ConcurrentHashMap<String, Fiche>()
        fun fiche(ip: String) = f.getOrPut(ip) { Fiche() }
        val verrou = c.applicationContext.getSystemService(WifiManager::class.java).createMulticastLock("zap").apply { setReferenceCounted(false); acquire() }
        try {
            coroutineScope {
                launchTout({ annonces(moi, ::fiche) }, { services(c, ::fiche) }, { portes(moi, ::fiche) })
            }
            f.entries.filter { it.value.ports.contains(8001) && it.value.modele.isEmpty() }.forEach { (ip, d) -> samsung(ip, d) }
        } finally { runCatching { verrou.release() } }
        f.map { (ip, d) -> decider(ip, d) }.filterNotNull().sortedBy { it.genre }
    }

    private suspend fun launchTout(vararg t: suspend () -> Unit) = coroutineScope { t.map { async { runCatching { it() } } }.awaitAll() }

    private fun decider(ip: String, d: Fiche): Appareil? {
        val lg = d.lg || (d.ports.any { it == 3000 || it == 3001 } && d.marque.contains("LG", true))
        val genre = when { d.box || 6466 in d.ports -> Genre.BOX; lg || 3001 in d.ports -> Genre.LG; else -> Genre.AUTRE }
        val tele = genre != Genre.AUTRE || d.ports.any { it in setOf(8001, 8002, 1925, 1926, 55000) } ||
            listOf("tv", "télé", "bravia", "viera", "aquos", "philips", "samsung", "sony", "panasonic", "hisense", "tcl").any { m -> "${d.nom} ${d.marque} ${d.modele}".contains(m, true) }
        if (!tele) return null
        return Appareil(ip, genre, d.nom.ifEmpty { if (genre == Genre.LG) "Télé LG" else if (genre == Genre.BOX) "Box Android TV" else "Appareil" }, d.marque, d.modele, d.ports.toSortedSet())
    }

    private fun annonces(moi: String, fiche: (String) -> Fiche) = DatagramSocket(InetSocketAddress(moi, 0)).use { s ->
        s.soTimeout = 500
        val cible = InetAddress.getByName("239.255.255.250")
        val lus = HashSet<String>(); val fin = System.currentTimeMillis() + 6000; var tour = 0
        while (System.currentTimeMillis() < fin) {
            if (tour++ % 4 == 0) for (st in listOf("ssdp:all", "upnp:rootdevice", "urn:lge-com:service:webos-second-screen:1", "urn:dial-multiscreen-org:service:dial:1")) {
                val m = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $st\r\n\r\n".toByteArray()
                runCatching { s.send(DatagramPacket(m, m.size, cible, 1900)) }
            }
            val limite = System.currentTimeMillis() + 500
            while (System.currentTimeMillis() < limite) {
                val p = DatagramPacket(ByteArray(4096), 4096)
                if (runCatching { s.receive(p) }.isFailure) break
                val t = String(p.data, 0, p.length); val ip = p.address.hostAddress ?: continue
                if (t.contains("webos", true)) fiche(ip).lg = true
                val lieu = Regex("(?im)^location:\\s*(\\S+)").find(t)?.groupValues?.get(1) ?: continue
                if (lus.add(lieu) && lieu.startsWith("http://$ip")) runCatching { decrire(lieu, fiche(ip)) }
            }
        }
    }

    private fun lire(url: String) = URL(url).openConnection().run { connectTimeout = 1500; readTimeout = 1500; getInputStream().use { String(it.readNBytes(60_000)) } }

    private fun decrire(lieu: String, d: Fiche) {
        val x = lire(lieu)
        fun b(n: String) = Regex("<$n>([^<]*)</$n>").find(x)?.groupValues?.get(1)?.trim() ?: ""
        if (d.nom.isEmpty()) d.nom = b("friendlyName")
        if (d.marque.isEmpty()) d.marque = b("manufacturer")
        val m = listOf(b("modelName"), b("modelNumber")).filter { it.isNotEmpty() && it != "1.0" }.distinct().joinToString(" ")
        if (m.length > d.modele.length) d.modele = m
    }

    private fun samsung(ip: String, d: Fiche) = runCatching {
        val o = JSONObject(lire("http://$ip:8001/api/v2/")).getJSONObject("device")
        d.marque = "Samsung"; d.modele = o.optString("modelName") + " " + o.optString("model"); if (d.nom.isEmpty()) d.nom = o.optString("name")
    }

    private suspend fun portes(moi: String, fiche: (String) -> Fiche) = coroutineScope {
        val base = moi.substringBeforeLast('.'); val file = Semaphore(60)
        (1..254).map { "$base.$it" }.filter { it != moi }.flatMap { ip -> PORTES.map { ip to it } }.map { (ip, p) ->
            async { file.withPermit { if (runCatching { Socket().use { s -> s.connect(InetSocketAddress(ip, p), 350) } }.isSuccess) fiche(ip).let { synchronized(it.ports) { it.ports.add(p) } } } }
        }.awaitAll()
    }

    @Suppress("DEPRECATION")
    private suspend fun services(c: Context, fiche: (String) -> Fiche) {
        val nsd = c.getSystemService(NsdManager::class.java)
        val vus = ConcurrentHashMap<String, NsdServiceInfo>(); val ecoutes = ArrayList<NsdManager.DiscoveryListener>()
        for (t in listOf("_androidtvremote2._tcp", "_googlecast._tcp")) {
            val e = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(s: NsdServiceInfo) { vus[s.serviceType + s.serviceName] = s }
                override fun onServiceLost(s: NsdServiceInfo) = Unit
                override fun onDiscoveryStarted(t: String) = Unit
                override fun onDiscoveryStopped(t: String) = Unit
                override fun onStartDiscoveryFailed(t: String, e: Int) = Unit
                override fun onStopDiscoveryFailed(t: String, e: Int) = Unit
            }
            runCatching { nsd.discoverServices(t, NsdManager.PROTOCOL_DNS_SD, e); ecoutes.add(e) }
        }
        delay(5000)
        ecoutes.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        // Android ne résout qu'un service à la fois
        for (s in vus.values) {
            val fini = kotlinx.coroutines.CompletableDeferred<NsdServiceInfo?>()
            runCatching {
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) { fini.complete(null) }
                    override fun onServiceResolved(i: NsdServiceInfo) { fini.complete(i) }
                })
            }.onFailure { fini.complete(null) }
            val i = kotlinx.coroutines.withTimeoutOrNull(3000) { fini.await() } ?: continue
            val ip = (i.host as? Inet4Address)?.hostAddress ?: continue
            val d = fiche(ip)
            if ("androidtvremote2" in s.serviceType) { d.box = true; if (d.nom.isEmpty()) d.nom = i.serviceName }
            i.attributes["fn"]?.let { d.nom = String(it) }
            i.attributes["md"]?.let { if (d.modele.isEmpty()) d.modele = String(it) }
        }
    }
}
