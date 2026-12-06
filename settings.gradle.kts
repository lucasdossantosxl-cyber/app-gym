pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    plugins {
        id("com.android.application") version "9.5.2"
        id("com.android.library") version "9.5.2"
        id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
        id("com.google.devtools.ksp") version "2.3.14"
        id("com.google.gms.google-services") version "4.6.0"
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.PREFER_SETTINGS
    repositories { google(); mavenCentral() }
}
rootProject.name = "MeuTreino"
include(":app")

val gymFrontend = file("gym/.upstream/frontend")
require(gymFrontend.resolve("android/app/src/main/assets/public/index.html").isFile) {
    "Prepare a interface e o catálogo com bash tools/prepare-gym.sh antes do primeiro build."
}
include(":gym")
val capacitorModules = mapOf(
    "capacitor-android" to "@capacitor/android/capacitor",
    "capacitor-app" to "@capacitor/app/android",
    "capacitor-filesystem" to "@capacitor/filesystem/android",
    "capacitor-local-notifications" to "@capacitor/local-notifications/android",
    "capacitor-share" to "@capacitor/share/android",
    "capacitor-splash-screen" to "@capacitor/splash-screen/android",
    "capacitor-mlkit-barcode-scanning" to "@capacitor-mlkit/barcode-scanning/android",
    "aparajita-capacitor-secure-storage" to "@aparajita/capacitor-secure-storage/android"
)
capacitorModules.forEach { (name, path) ->
    include(":" + name)
    project(":" + name).projectDir = gymFrontend.resolve("node_modules/" + path)
}
