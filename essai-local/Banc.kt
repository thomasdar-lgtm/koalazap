import com.koala.zap.*
import java.io.File
import java.util.Base64
fun verifier(n: String, ok: Boolean) { println((if (ok) "OK   " else "ECHEC ") + n); if (!ok) kotlin.system.exitProcess(1) }
fun main(a: Array<String>) {
    val f = File("/tmp/zap.p12"); val id = Identite.charger(f)
    File("/tmp/client.pem").writeText("-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(id.certificat.encoded) + "\n-----END CERTIFICATE-----\n")
    if (a[0] == "id") return
    verifier("identite relue a l'identique", Identite.charger(f).certificat == id.certificat)
    verifier("box non appairee refusee", runCatching { Box("127.0.0.1", id, 16466).connecter() }.isFailure)
    val p = Appairage("127.0.0.1", id, 16467); p.demarrer(); val code = File("/tmp/code").readText()
    verifier("mauvais code refuse", runCatching { p.terminer("000000") }.exceptionOrNull() is CodeFaux)
    p.terminer(code.lowercase()); p.close(); verifier("appairage", true)
    val b = Box("127.0.0.1", id, 16466); b.connecter(); Thread.sleep(400)
    verifier("box prete : ${b.modele}, ${b.appli}", b.ouverte && b.modele == "Xiaomi MiTV" && b.appli == "com.google.launcher" && b.allumee)
    b.touche(Touche.HAUT); b.ouvrirAppli("com.koala.tv"); Thread.sleep(400); verifier("appli suivie", b.appli == "com.koala.tv"); b.close()
    var vue = false; val l = Lg("127.0.0.1", "", 13001, 13000); val cle = l.connecter { vue = true }
    verifier("signature refusee, association sans elle, demande vue", cle == "CLE" && vue && l.sansSignature)
    vue = false; l.connecter { vue = true }; verifier("2e connexion sans demande", !vue)
    verifier("source", l.affiche() == "com.webos.app.home"); verifier("son", l.sortieSon() == "external_optical" && l.volume() == "12")
    var son = 0; var app = ""; l.suivre("audio/getVolume") { son = it.getJSONObject("volumeStatus").getInt("volume") }; l.suivre("com.webos.applicationManager/getForegroundAppInfo") { app = it.getString("appId") }
    l.lancer("audio/volumeUp"); l.ouvrirAppli("com.koala.tv"); Thread.sleep(400); verifier("suivi du son ($son) et de l'appli ($app)", son == 13 && app == "com.koala.tv")
    verifier("applis et prises", l.applis().size == 2 && l.entrees().single().nom == "Box")
    l.demander("audio/volumeUp"); verifier("erreur remontee", runCatching { l.demander("audio/volumeDown") }.exceptionOrNull()?.message == "404 no such service")
    l.touche("VOLUMEUP"); l.touche("ENTER"); verifier("adresses", l.adresses().size == 2); verifier("prises " + l.prises(), l.prises() == "hdmi1=Box")
    val d = Diagnostic.mesurer(l, "banc") { println("     $it") }; verifier("diagnostic : la tele reagit", d.size == 3 && d.all { it.second })
    Thread.sleep(300); l.close(); verifier("reveil", Lg.paquetReveil("AA:BB:CC:00:11:22").size == 102)
    kotlin.system.exitProcess(0)
}
