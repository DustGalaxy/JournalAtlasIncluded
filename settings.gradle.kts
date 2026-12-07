pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"
        id("net.fabricmc.fabric-loom-remap") version "1.19-SNAPSHOT"
        id("dev.kikugie.stonecutter") version "0.10"
    }
}

plugins {
    id("dev.kikugie.stonecutter")
}

rootProject.name = "journal_atlas_included"

stonecutter {
    create(rootProject) {
        version("1.21.1", "1.21.1").buildscript("build.remap.gradle.kts")
        version("1.21.11", "1.21.11").buildscript("build.remap.gradle.kts")
        version("26.3", "26.3").buildscript("build.unobf.gradle.kts")
        vcsVersion = "26.3"
    }
}
