import java.util.Properties
import java.security.KeyStore
import java.security.MessageDigest
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
// Password of the original release key: env ELITE_STORE_PASSWORD, or signing/signing.properties (storePassword=...)
val elitePassword: String? = System.getenv("ELITE_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("signing/signing.properties").takeIf { it.exists() }
        ?.let { f -> Properties().also { p -> f.inputStream().use(p::load) }.getProperty("storePassword") }?.takeIf { it.isNotBlank() }
android {
    namespace = "com.abrothers.swiftplayer"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.abrothers.swiftplayer"
        minSdk = 26
        targetSdk = 34
        versionCode = 15
        versionName = "1.0"
    }
    buildFeatures { buildConfig = true }
    signingConfigs { create("eliteRelease") {
        storeFile = file(System.getenv("ELITE_KEYSTORE") ?: "../signing/elite-release.p12")
        storePassword = elitePassword
        keyAlias = "elite-player"
        keyPassword = elitePassword
    } }
    buildTypes {
    // Debug APK (the "assembleDebug" build) is signed with the ORIGINAL key when its password is available, otherwise the normal debug key.
    getByName("debug") { if (elitePassword != null) signingConfig = signingConfigs.getByName("eliteRelease") }
    getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        isDebuggable = false
        // original key when its password is available, otherwise the debug key so the build still succeeds
        signingConfig = if (elitePassword != null) signingConfigs.getByName("eliteRelease") else signingConfigs.getByName("debug")
    } }
    
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxHeapSize = "512m"; it.maxParallelForks = 1 }
    }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}


val verifyReleaseCertificate by tasks.registering {
    onlyIf { elitePassword != null }
    doLast {
        val path=System.getenv("ELITE_KEYSTORE") ?: rootProject.file("signing/elite-release.p12").path
        val password=elitePassword!!.toCharArray()
        try {
            val store=KeyStore.getInstance("PKCS12")
            file(path).inputStream().use { store.load(it,password) }
            check(store.isKeyEntry("elite-player")) { "Release private key alias elite-player not found" }
            val cert=store.getCertificate("elite-player")
            val hash=MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }
            check(hash=="9a04a395fd00ec6556597f12a25c41ee9d7d4cc09128dd01e85895acb425e7ac") { "Wrong Swift release certificate. Use the original keystore." }
        } finally { password.fill('\u0000') }
    }
}
tasks.matching { it.name=="validateSigningRelease" }.configureEach { dependsOn(verifyReleaseCertificate) }
