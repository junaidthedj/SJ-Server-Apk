plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sjserver.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.sjserver.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 6
        versionName = "6.0 Ultimate"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    signingConfigs {
        create("release") {
            val ksFile = file("sj_release.jks")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("SJ_STORE_PASS") ?: "sjserver7620"
                keyAlias = System.getenv("SJ_KEY_ALIAS") ?: "sjserver"
                keyPassword = System.getenv("SJ_KEY_PASS") ?: "sjserver7620"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            val ksFile = file("sj_release.jks")
            if (ksFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.biometric:biometric:1.1.0")
}
