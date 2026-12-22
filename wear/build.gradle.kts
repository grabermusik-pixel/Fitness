plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
android {
    namespace = "com.grabermusik.fitness"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.grabermusik.fitness"
        minSdk = 30
        targetSdk = 35
        versionCode = run
        versionName = "0.1.$run"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }   // Wear OS läuft oft mit 32-Bit-Programmen
    }
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/fitness.jks")
            storePassword = "fitness123"
            keyAlias = "fitness"
            keyPassword = "fitness123"
        }
    }
    buildTypes {
        release { isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"); signingConfig = signingConfigs.getByName("release") }
        debug { signingConfig = signingConfigs.getByName("release") }
    }
    lint { abortOnError = false; textReport = true; checkReleaseBuilds = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}"; excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"; excludes += "org/bouncycastle/pqc/**" }
        // komprimiert ablegen: die Datei wird viel kleiner und lässt sich per WLAN übertragen
        dex { useLegacyPackaging = true }
        jniLibs { useLegacyPackaging = true }
    }
}
composeCompiler { includeComposeMappingFile.set(false) }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.wear.compose:compose-material:1.4.1")
    implementation("androidx.wear.compose:compose-foundation:1.4.1")
    implementation("androidx.health:health-services-client:1.1.0-alpha05")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.wear.protolayout:protolayout-material:1.2.1")
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")
    implementation("com.google.guava:guava:33.3.1-android")
    // Zifferblätter aus der App auf die Uhr legen (wie im Zifferblatt Studio)
    implementation("androidx.wear.watchfacepush:watchfacepush:1.0.0")
    implementation("com.google.android.wearable.watchface.validator:validator-push-android:1.0.0-alpha09") { exclude(group = "com.google.guava", module = "listenablefuture") }
    implementation("com.android.tools.build:apksig:9.2.1")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.84")
}
