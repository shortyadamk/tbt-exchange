plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Set by the release workflow from a tag such as v1.2.3
val appVersion = System.getenv("APP_VERSION") ?: "1.0.0"
val (major, minor, patch) = appVersion.split(".").map { it.toInt() }
val keystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.example.currency"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.touristbytrade.exchange"
        minSdk = 29
        targetSdk = 34
        versionCode = major * 10000 + minor * 100 + patch
        versionName = appVersion
    }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storeType = "pkcs12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "upload"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
