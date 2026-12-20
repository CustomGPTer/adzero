// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
val signingProps = Properties().apply {
    val f = rootProject.file("keys/signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
android {
    namespace = "uk.jj.adzero"
    compileSdk = 35
    buildToolsVersion = "37.0.0"
    defaultConfig { applicationId = "uk.jj.adzero"; minSdk = 29; targetSdk = 35; versionCode = 8; versionName = "1.0.7"; testInstrumentationRunner = "uk.jj.adzero.AdZeroDeviceTests" }
    buildFeatures { compose = true }
    // The release key is kept privately in keys/ and is never published.
    // keys/signing.properties names the .jks file and its passwords.
    // Without it, the build makes an unsigned APK.
    signingConfigs { if (signingProps.getProperty("storeFile") != null) create("release") {
        storeFile = rootProject.file(signingProps.getProperty("storeFile"))
        storePassword = signingProps.getProperty("storePassword")
        keyAlias = signingProps.getProperty("keyAlias")
        keyPassword = signingProps.getProperty("keyPassword")
    } }
    buildTypes { release { signingConfigs.findByName("release")?.let { signingConfig = it }; isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui:1.8.0")
    implementation("androidx.compose.foundation:foundation:1.8.0")
    implementation("androidx.compose.material3:material3:1.3.2")
}
