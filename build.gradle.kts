plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
    id("maven-publish")
}

val mcVersion = property("minecraft_version").toString()
val modVersion = property("mod_version").toString()
val archivesBaseName = property("archives_base_name").toString()
val loaderVersion = property("loader_version").toString()
val fabricVersion = property("fabric_version").toString()
val javaVersion = property("java_version").toString().toInt()
val mcDep = property("mc_dep").toString()

version = "$modVersion+$mcVersion"
group = property("maven_group").toString()

base {
    archivesName.set(archivesBaseName)
}

repositories {
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricVersion")
    implementation(fileTree("../MeltTape/versions/26.3/build/libs") {
        include("journal_included-*+26.3.jar")
        exclude("*-sources.jar")
    })

    testImplementation("net.fabricmc:fabric-loader-junit:$loaderVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.0")
}

tasks.processResources {
    inputs.property("version", project.version)
    inputs.property("mc_dep", mcDep)
    inputs.property("java_version", javaVersion)

    filesMatching("fabric.mod.json") {
        expand(
            mapOf(
                "version" to project.version,
                "mc_dep" to mcDep,
                "java_version" to javaVersion
            )
        )
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaVersion)
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    from("LICENSE") {
        rename { "${it}_$archivesBaseName" }
    }
}

val exportModJar = tasks.register("exportModJar") {
    onlyIf { System.getenv("CI") == null && rootProject.projectDir.parentFile?.name == "mine-mods" }
    mustRunAfter("jar")
    doLast {
        val jarFile = tasks.jar.get().archiveFile.get().asFile
        if (!jarFile.exists()) {
            return@doLast
        }
        val distDir = rootProject.projectDir.parentFile.resolve("dist").resolve(mcVersion)
        distDir.mkdirs()
        distDir.listFiles { f -> f.isFile && f.name.startsWith("$archivesBaseName-") && f.name.endsWith(".jar") }
            ?.forEach { old -> if (old.name != jarFile.name) old.delete() }
        try {
            jarFile.copyTo(distDir.resolve(jarFile.name), overwrite = true)
            logger.lifecycle("Exported ${jarFile.name} -> ${distDir.absolutePath}")
        } catch (ex: java.io.IOException) {
            logger.warn("Could not export ${jarFile.name} to ${distDir.absolutePath}: ${ex.message}")
        }
    }
}

tasks.named("build") {
    finalizedBy(exportModJar)
}

tasks.named("test") {
    finalizedBy(exportModJar)
}
