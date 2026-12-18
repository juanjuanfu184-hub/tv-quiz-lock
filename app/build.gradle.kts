plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tvquizlock.mvp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tvquizlock.mvp"
        minSdk = 23
        targetSdk = 34
        versionCode = 14
        versionName = "0.2.3"
    }

    signingConfigs {
        create("stableDebug") {
            storeFile = file("../debug.p12")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "PKCS12"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("stableDebug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // Leanback is NOT used in v0.1 on purpose: the lock screen and the
    // launcher are plain full-screen Activities so they work identically
    // on Xiaomi PatchWall, TCL, Hisense VIDAA-Android and Skyworth.
    // Leanback rows are a Week-2 polish item, not a lock requirement.
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("androidx.lifecycle:lifecycle-service:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // No network library in v0.1: LAN pairing uses HttpURLConnection +
    // NanoHTTPD-style raw socket in PairingServer.kt (stdlib only) so the
    // APK has no third-party network dependency to audit in Week 3.
    // Question bank is a bundled asset: question-bank/*.json copied at build
    // time (see README.md §4). No Room in v0.1 — SharedPreferences + files.
}
