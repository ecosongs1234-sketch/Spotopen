plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.spotopen.s23"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.spotopen.s23"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("SPOTOPEN_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("SPOTOPEN_VERSION_NAME") ?: "1.0.0"
    }

    signingConfigs {
        val ksPath = System.getenv("SPOTOPEN_KEYSTORE_PATH")
        val ksPass = System.getenv("SPOTOPEN_KEYSTORE_PASS")
        val alias = System.getenv("SPOTOPEN_KEY_ALIAS")
        val aliasPass = System.getenv("SPOTOPEN_KEY_PASS")
        if (!ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() && !alias.isNullOrBlank() && !aliasPass.isNullOrBlank()) {
            create("fixed") {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = alias
                keyPassword = aliasPass
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("fixed")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        aidl = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
