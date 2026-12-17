plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dorna.kiosk"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dorna.kiosk"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "1.8"
    }

    signingConfigs {
        create("release") {
            storeFile = file("kiosk.keystore")
            storePassword = "kiosk-internal"
            keyAlias = "kiosk"
            keyPassword = "kiosk-internal"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("com.google.android.material:material:1.12.0")
}
