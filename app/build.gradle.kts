plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.blazecore"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.blazecore.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "1.0.0uji"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*", "/META-INF/INDEX.LIST") }
    }
    lint { abortOnError = false }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // Wireless Debugging: pairing kode 6 digit (SPAKE2 + TLS 1.3) dan koneksi ADB di dalam aplikasi.
    // Conscrypt dibutuhkan libadb untuk TLS 1.3 (export keying material) di Android 11+.
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
}
