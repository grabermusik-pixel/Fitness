pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral(); maven { url = uri("https://jitpack.io"); content { includeGroup("com.github.xgouchet") } } }
}
rootProject.name = "Fitness"
include(":app", ":wear", ":zifferblatt")
