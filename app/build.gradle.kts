import java.time.OffsetDateTime
import java.time.ZoneOffset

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
        minSdk = 28
        targetSdk = 35
        versionCode = run
        ndk { abiFilters += "arm64-v8a" }   // Texterkennung nur für dein Handy, sonst würde die App viermal so viel davon mitbringen
        versionName = "0.1.$run"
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
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
        debug { signingConfig = signingConfigs.getByName("release") }
    }
    lint { abortOnError = false; textReport = true; checkReleaseBuilds = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}
composeCompiler { includeComposeMappingFile.set(false) }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.health.connect:connect-client:1.1.0-alpha11")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.google.mlkit:genai-prompt:1.0.0")   // Gemini Nano auf dem Gerät
    // Googles KI-Bibliothek bricht mit älteren Versionen beim Laden ab (NoSuchMethodError)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")   // muss zum Modell passen (dieses braucht mindestens 0.20)   // Gemma 4 auf dem Gerät
    implementation("com.google.mlkit:text-recognition:16.0.1")   // liest das Schild am Gerät; Modell steckt in der App
    testImplementation("junit:junit:4.13.2")
}

// Tests laufen immer am Nachmittag, egal wann gebaut wird. Regeln für die Nacht bekommen ihre Uhrzeit im Test ausdrücklich.
tasks.withType<Test>().configureEach {
    val h = OffsetDateTime.now(ZoneOffset.UTC).hour
    val off = (14 - h).let { if (it < -12) it + 24 else it }
    systemProperty("user.timezone", "GMT" + (if (off < 0) "-" else "+") + "%02d:00".format(Math.abs(off)))
}
