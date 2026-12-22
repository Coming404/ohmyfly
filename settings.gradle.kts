pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ohmyfly"
include(":shared", ":androidApp", ":miuix-squircle", ":scripta")
project(":scripta").projectDir = file("native-core/templates/scripta")
project(":miuix-squircle").projectDir = file("ui-shapes")
