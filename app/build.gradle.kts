plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val lavaCompact = providers.gradleProperty("lavaCompact").orNull == "true"
android {
    namespace = "app.sahayak"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.sahayak"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-v1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Only Hindi resources are shipped (plus default); keeps the APK small.
        androidResources {
            if (providers.gradleProperty("voicePack").orNull=="true") ignoreAssetsPattern = "model.onnx"
            localeFilters += listOf("hi")
            // Voice model and 3D character binaries are mapped directly without compression.
            noCompress += listOf("onnx", "glb", "bin")
        }
    }

    buildTypes {
        debug {
            // No applicationId suffix: static launcher shortcuts must name the real package.
            versionNameSuffix = if (lavaCompact) "-nano5-20m-cp046b" else "-nano5-20m-debug"
            if (lavaCompact) ndk { abiFilters += "arm64-v8a" }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Phones only (the wake-word engine ships native code per CPU type).
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Release signing is configured outside the repository (see BUILD_AND_RELEASE.md).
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
        if (lavaCompact) jniLibs.useLegacyPackaging = true
        resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module", "DebugProbesKt.bin") }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
        disable += setOf("MissingTranslation")
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":engine"))
    // Offline wake word "बिल्लू" (Apache-2.0); JNA is needed as an AAR for its native bridge.
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation(libs.jna) { artifact { type = "aar" } }
    // On-device neural Hindi voice (sherpa-onnx v1.12.14, Apache-2.0), from its GitHub release.
    // Not 2.x: those builds dropped the espeak-ng phonemizer, so Piper voices produce no audio (seen on device).
    implementation(files("libs/sherpa-onnx-1.12.14.aar"))
    // Google Filament real-time 3D PBR + glTF/GLB character renderer (Apache-2.0, 100% offline)
    implementation(libs.filament.android)
    implementation(libs.gltfio.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}
