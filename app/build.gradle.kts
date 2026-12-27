plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// A verzió egyetlen forrása a repó gyökerében lévő VERSION fájl (pl. 1.11 vagy 1.11.2).
// A versionCode ebből számolódik: 1.11 -> 11100, 1.11.2 -> 11102.
val appVersion: String = rootProject.file("VERSION").readText().trim()
    .also { require(Regex("""\d+\.\d+(\.\d+)?""").matches(it)) { "A VERSION fájl formátuma 1.2 vagy 1.2.3 legyen, ez: '$it'" } }
val appVersionCode: Int = appVersion.split(".").map { it.toInt() }
    .let { p -> p[0] * 10000 + p.getOrElse(1) { 0 } * 100 + p.getOrElse(2) { 0 } }

android {
    namespace = "hu.sleepy.zbxmobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "hu.sleepy.zbxmobile"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersion
    }
    // Saját kulcs a CI-ban / lokálisan környezeti változókból; hiányában a tárolóbeli projekt-kulcs.
    signingConfigs {
        // A debug build a tárolóban lévő stabil projekt-kulccsal íródik alá (signing/README.md), így a CI-ban
        // minden build ugyanazzal a kulccsal készül, és az új verzió felülre telepíthető a régire.
        getByName("debug") {
            val projectKey = rootProject.file("signing/zabbix.jks")
            if (projectKey.exists()) {
                storeFile = projectKey
                storePassword = "zabbix"
                keyAlias = "zabbix"
                keyPassword = "zabbix"
            }
        }
        create("release") {
            val ks = System.getenv("ZBX_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("ZBX_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZBX_KEY_ALIAS")
                keyPassword = System.getenv("ZBX_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (System.getenv("ZBX_KEYSTORE") != null)
                signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        resources {
            excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")
        }
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")
}
