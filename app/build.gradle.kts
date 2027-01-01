plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "id.web.bearroom.pro"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.web.bearroom.pro"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Pangkas resource bahasa yang tidak dipakai ("in" = kode resource Android untuk Indonesia)
        resourceConfigurations += listOf("en", "in", "id")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            // Optimal untuk ponsel Android 64-bit modern (Snapdragon/Dimensity/Exynos) agar APK ringan
            abiFilters += listOf("arm64-v8a")
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // Jangan kompres model ONNX agar mmap load dari assets instan & hemat RAM
        noCompress += listOf("onnx", "ort")
    }

    packaging {
        jniLibs {
            // Kompres .so (ONNX Runtime) di dalam APK agar ukuran file APK jauh lebih kecil
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.version",
                "META-INF/INDEX.LIST",
                "DebugProbesKt.bin"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Core & Lifecycle
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Jetpack Compose Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Kotlin Coroutines & Serialization (Non-destructive EditState JSON)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Coil ringan untuk Filmstrip thumbnail cache (<100ms switch)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // EXIF Metadata preservation (Camera, Lens, ISO, Aperture, GPS, Orientation)
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // ONNX Runtime Mobile (LaMa AI Generative Eraser 100% Offline via NNAPI / XNNPACK)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")

    // Unit Test
    testImplementation("junit:junit:4.13.2")
}
