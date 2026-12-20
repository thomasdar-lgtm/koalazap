package com.koala.zap

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** Appareils de la maison : certificats faits par eux-mêmes, aucune autorité ne peut les vérifier. */
object ToutAccepter : X509TrustManager {
    override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) = Unit
    override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) = Unit
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Identité de Koalazap pour les box Android TV, créée une fois sur le téléphone et jamais partagée. */
class Identite(val cle: PrivateKey, val certificat: X509Certificate) {
    val contexte: SSLContext = SSLContext.getInstance("TLS").apply {
        init(arrayOf(object : X509ExtendedKeyManager() {
            override fun chooseClientAlias(t: Array<out String>?, i: Array<out Principal>?, s: Socket?) = "zap"
            override fun chooseEngineClientAlias(t: Array<out String>?, i: Array<out Principal>?, e: SSLEngine?) = "zap"
            override fun getClientAliases(t: String?, i: Array<out Principal>?) = arrayOf("zap")
            override fun getServerAliases(t: String?, i: Array<out Principal>?): Array<String>? = null
            override fun chooseServerAlias(t: String?, i: Array<out Principal>?, s: Socket?): String? = null
            override fun getCertificateChain(a: String?) = arrayOf(certificat)
            override fun getPrivateKey(a: String?) = cle
        }), arrayOf(ToutAccepter), SecureRandom())
    }

    companion object {
        private val MDP = "zap".toCharArray()

        fun charger(f: File): Identite {
            val ks = KeyStore.getInstance("PKCS12")
            if (f.exists()) runCatching {
                f.inputStream().use { ks.load(it, MDP) }
                return Identite(ks.getKey("zap", MDP) as PrivateKey, ks.getCertificate("zap") as X509Certificate)
            }
            val paire = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val nom = X500Name("CN=Koalazap")
            val an = 365L * 24 * 3600 * 1000
            val cert = JcaX509CertificateConverter().getCertificate(
                JcaX509v3CertificateBuilder(nom, BigInteger(63, SecureRandom()).add(BigInteger.ONE), Date(System.currentTimeMillis() - an), Date(System.currentTimeMillis() + 20 * an), nom, paire.public)
                    .build(JcaContentSignerBuilder("SHA256withRSA").build(paire.private)),
            )
            ks.load(null, MDP)
            ks.setKeyEntry("zap", paire.private, MDP, arrayOf(cert))
            f.outputStream().use { ks.store(it, MDP) }
            return Identite(paire.private, cert)
        }
    }
}

/** Le strict nécessaire de Protocol Buffers pour parler à Android TV. */
class Message {
    private val o = ByteArrayOutputStream()
    private fun varint(v: Long) { var x = v; while (x and 0x7FL.inv() != 0L) { o.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }; o.write(x.toInt()) }
    fun nombre(champ: Int, v: Int) = apply { varint((champ shl 3).toLong()); varint(v.toLong()) }
    fun octets(champ: Int, b: ByteArray) = apply { varint(((champ shl 3) or 2).toLong()); varint(b.size.toLong()); o.write(b) }
    fun texte(champ: Int, t: String) = octets(champ, t.toByteArray())
    fun sous(champ: Int, f: Message.() -> Unit) = octets(champ, Message().apply(f).fin())
    fun fin(): ByteArray = o.toByteArray()

    companion object {
        /** Décode un message : numéro de champ → dernière valeur (Long ou ByteArray). */
        fun lire(b: ByteArray): Map<Int, Any> {
            val r = HashMap<Int, Any>(); var i = 0
            fun varint(): Long { var v = 0L; var d = 0; while (true) { val x = b[i++].toInt(); v = v or ((x and 0x7F).toLong() shl d); if (x and 0x80 == 0) return v; d += 7 } }
            while (i < b.size) {
                val t = varint().toInt(); val n = t ushr 3
                when (t and 7) {
                    0 -> r[n] = varint()
                    1 -> i += 8
                    2 -> { val l = varint().toInt(); r[n] = b.copyOfRange(i, i + l); i += l }
                    5 -> i += 4
                    else -> throw IOException("Message illisible")
                }
            }
            return r
        }
        fun Map<Int, Any>.sous(n: Int) = (this[n] as? ByteArray)?.let { lire(it) }
        fun Map<Int, Any>.texte(n: Int) = (this[n] as? ByteArray)?.let { String(it) } ?: ""
        fun Map<Int, Any>.nombre(n: Int) = (this[n] as? Long)?.toInt() ?: 0
    }
}

private fun InputStream.recevoir(): ByteArray {
    var l = 0; var d = 0
    while (true) { val x = read(); if (x < 0) throw EOFException("Connexion fermée par l'appareil"); l = l or ((x and 0x7F) shl d); if (x and 0x80 == 0) break; d += 7 }
    val b = ByteArray(l); var n = 0
    while (n < l) { val k = read(b, n, l - n); if (k < 0) throw EOFException("Connexion fermée par l'appareil"); n += k }
    return b
}

private fun SSLSocket.envoyer(m: Message) = synchronized(this) {
    val c = m.fin(); val t = ByteArrayOutputStream(); var x = c.size
    while (x > 0x7F) { t.write((x and 0x7F) or 0x80); x = x ushr 7 }
    t.write(x); t.write(c)
    outputStream.write(t.toByteArray()); outputStream.flush()
}

private fun Identite.ouvrir(ip: String, port: Int): SSLSocket {
    val s = Socket(); s.connect(InetSocketAddress(ip, port), 5000)
    return (contexte.socketFactory.createSocket(s, ip, port, true) as SSLSocket).apply { soTimeout = 10000; tcpNoDelay = true; startHandshake() }
}

class CodeFaux : IOException("Code incorrect")

/** Première rencontre avec la box : elle affiche un code à 6 caractères, à recopier. */
class Appairage(private val ip: String, private val id: Identite, private val port: Int = 6467) : Closeable {
    private lateinit var s: SSLSocket
    private fun base() = Message().nombre(1, 2).nombre(2, 200)
    private fun attendre(champ: Int) = with(Message) {
        val m = lire(s.inputStream.recevoir())
        if (m.nombre(2) == 402) throw CodeFaux()
        if (m.nombre(2) != 200) throw IOException("Refus de la box (${m.nombre(2)})")
        if (champ !in m) throw IOException("Réponse inattendue de la box")
    }

    /** Au retour, le code est affiché à l'écran. */
    fun demarrer() {
        s = id.ouvrir(ip, port)
        s.envoyer(base().sous(10) { texte(1, "atvremote"); texte(2, "Koalazap") }); attendre(11)
        s.envoyer(base().sous(20) { sous(1) { nombre(1, 3); nombre(2, 6) }; nombre(3, 1) }); attendre(20)
        s.envoyer(base().sous(30) { sous(1) { nombre(1, 3); nombre(2, 6) }; nombre(2, 1) }); attendre(31)
    }

    fun terminer(code: String) {
        val c = code.trim().uppercase()
        if (!Regex("[0-9A-F]{6}").matches(c)) throw CodeFaux()
        val h = MessageDigest.getInstance("SHA-256")
        fun ajouter(n: BigInteger) { val b = n.toByteArray(); h.update(if (b.size > 1 && b[0] == 0.toByte()) b.copyOfRange(1, b.size) else b) }
        for (k in listOf(id.certificat.publicKey, s.session.peerCertificates[0].publicKey)) { k as RSAPublicKey; ajouter(k.modulus); ajouter(k.publicExponent) }
        h.update(byteArrayOf(c.substring(2, 4).toInt(16).toByte(), c.substring(4, 6).toInt(16).toByte()))
        val secret = h.digest()
        if ((secret[0].toInt() and 0xFF) != c.substring(0, 2).toInt(16)) throw CodeFaux()
        s.envoyer(base().sous(40) { octets(1, secret) }); attendre(41)
    }

    override fun close() { if (::s.isInitialized) runCatching { s.close() } }
}

object Touche { const val ACCUEIL = 3; const val RETOUR = 4; const val HAUT = 19; const val BAS = 20; const val GAUCHE = 21; const val DROITE = 22; const val OK = 23; const val MARCHE = 26; const val LECTURE = 85 }

/** Télécommande d'une box Android TV déjà appairée. */
class Box(private val ip: String, private val id: Identite, private val port: Int = 6466, private val surChangement: () -> Unit = {}) : Closeable {
    @Volatile private var s: SSLSocket? = null
    @Volatile var modele = ""; private set
    @Volatile var appli = ""; private set
    @Volatile var allumee = false; private set
    @Volatile var prete = false; private set
    val ouverte get() = s?.isClosed == false && prete

    /** Se connecte et attend que la box soit prête. Échoue si elle ne reconnaît pas Koalazap. */
    fun connecter() {
        close(); prete = false
        val k = id.ouvrir(ip, port); s = k
        k.soTimeout = 10000
        while (!prete) traiter(k, k.inputStream.recevoir())
        k.soTimeout = 30000
        Thread({
            runCatching { while (!k.isClosed) traiter(k, k.inputStream.recevoir()) }
            runCatching { k.close() }; if (s === k) prete = false; surChangement()
        }, "box-$ip").apply { isDaemon = true }.start()
    }

    // Fonctions annoncées : ping, touches, clavier (donne l'appli affichée), marche, volume, ouverture d'appli
    private var fonctions = 1 or 2 or 4 or 32 or 64 or 512

    private fun traiter(k: SSLSocket, b: ByteArray) = with(Message) {
        val m = lire(b)
        m.sous(1)?.let { c ->
            c.sous(2)?.let { modele = (it.texte(2) + " " + it.texte(1)).trim() }
            fonctions = fonctions and c.nombre(1)
            k.envoyer(Message().sous(1) { nombre(1, fonctions); sous(2) { nombre(3, 1); texte(4, "1"); texte(5, "atvremote"); texte(6, "1.0.0") } })
        }
        if (2 in m) k.envoyer(Message().sous(2) { nombre(1, fonctions) })
        m.sous(8)?.let { p -> k.envoyer(Message().sous(9) { nombre(1, p.nombre(1)) }) }
        m.sous(20)?.sous(1)?.let { a -> appli = a.texte(12); surChangement() }
        m.sous(40)?.let { allumee = it.nombre(1) == 1; prete = true; surChangement() }
        Unit
    }

    private fun envoyer(m: Message) = (s?.takeIf { ouverte } ?: throw IOException("Box déconnectée")).envoyer(m)
    fun touche(code: Int) = envoyer(Message().sous(10) { nombre(1, code); nombre(2, 3) })
    fun lien(l: String) = envoyer(Message().sous(90) { texte(1, l) })
    fun ouvrirAppli(paquet: String) = lien("market://launch?id=$paquet")

    override fun close() { runCatching { s?.close() }; s = null }
}
