plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "io.github.pdjm.livetv"
    compileSdk = 37

    defaultConfig {
        // Its own app beside the mpv one (livetv branch), to compare both on the same phone
        applicationId = "io.github.pdjm.livetv.media3"
        minSdk = 26
        targetSdk = 36
        // Each CI build installs as an update of the last: the GitHub Actions run number
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "0.1.$run"

        // 64-bit ARM only (recent phones and tablets): the FFmpeg decoder for one processor
        ndk { abiFilters += "arm64-v8a" }
    }

    // No x86_64 on purpose (see abiFilters): ChromeOS and the emulator are not targets
    lint { disable += "ChromeOsAbiSupport" }

    // One fixed key for every release build: Android updates an app only with an APK signed by
    // the same key. The key is not in the repository: CI writes it from its secrets
    // (LIVETV_KEYSTORE_FILE, LIVETV_KEYSTORE_PASSWORD); without them no release APK is signed.
    val releaseKey = System.getenv("LIVETV_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.isFile }
    if (releaseKey != null) {
        signingConfigs {
            create("release") {
                storeFile = releaseKey
                storePassword = System.getenv("LIVETV_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LIVETV_KEY_ALIAS") ?: "livetv"
                keyPassword = System.getenv("LIVETV_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8: unused code and resources removed, the rest shortened
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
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
            // Native libraries compressed in the APK (about half the download), unpacked at install
            useLegacyPackaging = true
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.gson)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Video engine: Media3 ExoPlayer (MPEG-TS, HLS); subtitles drawn by its SubtitleView;
    // FFmpeg audio decoders (AC-3, E-AC-3, MP2, DTS…) from the Jellyfin project (GPL-3.0)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.jellyfin.ffmpeg)

    testImplementation(libs.junit)
    testImplementation(libs.kxml2)
}
