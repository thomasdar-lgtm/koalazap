plugins { kotlin("jvm") version "2.0.21"; application }
repositories { mavenCentral() }
dependencies { implementation("com.squareup.okhttp3:okhttp:4.12.0"); implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1"); implementation("org.json:json:20240303") }
kotlin.sourceSets["main"].kotlin.srcDirs("../app/src/main/java")
kotlin.sourceSets["main"].kotlin.include("**/AndroidTv.kt", "**/Lg.kt", "**/LgManifeste.kt", "**/Diagnostic.kt", "**/Banc.kt")
kotlin.sourceSets["main"].kotlin.srcDir(".")
application { mainClass.set("BancKt") }
