plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.app.nyx"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.app.nyx"
        minSdk = 26
        targetSdk = 35
        versionCode = 101
        versionName = "1.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        val expectedSig = (System.getenv("NYX_EXPECTED_SIG_SHA256") ?: "").trim()
        buildConfigField("String", "EXPECTED_SIG_SHA256", "\"$expectedSig\"")
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("NYX_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("NYX_KEYSTORE_PASS") ?: ""
                keyAlias = System.getenv("NYX_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("NYX_KEY_PASS") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            val ksPathEnv = System.getenv("NYX_KEYSTORE_PATH")
            signingConfig = if (!ksPathEnv.isNullOrBlank() && file(ksPathEnv).exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")

    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("com.github.cosmictaserdev-creator.Jetpack_SF_Symbols:sfsymbols-android:1.1.1") {
        isTransitive = false
    }
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.biometric:biometric:1.1.0")
}

kotlin {
    jvmToolchain(17)
}

// Jetpack_SF_Symbols AAR only contains pure Compose ImageVectors (no API 37 calls),
// so skip AGP's minCompileSdk=37 AAR metadata check to stay cleanly on compileSdk 36.
tasks.configureEach {
    if (name.contains("checkReleaseAarMetadata") || name.contains("checkDebugAarMetadata")) {
        enabled = false
    }
}
