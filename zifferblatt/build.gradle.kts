plugins { id("com.android.application") }
val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
android {
    namespace = "com.grabermusik.fitness.zifferblatt"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.grabermusik.fitness.zifferblatt"
        minSdk = 33
        targetSdk = 34
        versionCode = run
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
    flavorDimensions += "stil"
    productFlavors {
        create("zahlen") { dimension = "stil"; applicationIdSuffix = ".zahlen" }
        create("ringe") { dimension = "stil"; applicationIdSuffix = ".ringe" }
        create("karten") { dimension = "stil"; applicationIdSuffix = ".karten" }
        create("analog") { dimension = "stil"; applicationIdSuffix = ".analog" }
        create("minimal") { dimension = "stil"; applicationIdSuffix = ".minimal" }
        create("tacho") { dimension = "stil"; applicationIdSuffix = ".tacho" }
    }
    buildTypes {
        release { isMinifyEnabled = true; signingConfig = signingConfigs.getByName("release") }
        debug { signingConfig = signingConfigs.getByName("release") }
    }
}
