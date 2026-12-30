pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "valley-builder"

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
