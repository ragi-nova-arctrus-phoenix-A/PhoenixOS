plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.socialos"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.socialos"
        minSdk = 26
        targetSdk = 35
        // Both supported phones are 64-bit ARM; ship one complete, non-split APK
        // with only the native ABI they can execute.
        // CI may override this only for emulator-based database tests. APK builds
        // retain the standalone ARM64 default.
        val testAbi = providers.gradleProperty("phoenixos.testAbi").orNull
        ndk { abiFilters += (testAbi ?: "arm64-v8a") }
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Ship one standalone ARM64 APK, not a set of ABI split files. The two
    // supported test phones are 64-bit ARM; the APK checker validates its signature,
    // package metadata, ZIP integrity and exact native ABI before release.
    splits {
        abi {
            isEnable = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.sqlite:sqlite-framework:2.5.0")
    implementation("net.zetetic:android-database-sqlcipher:4.5.4")
    implementation("androidx.sqlite:sqlite-ktx:2.7.1")

    // On-device language model runtime. Model files remain user-imported.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
    // Official sherpa-onnx release AAR is fetched and SHA-256 verified by CI.
    // Run scripts/fetch-sherpa-onnx-runtime.sh before building locally.
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))

    // Bundled ML Kit models run locally without cloud processing.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
}
