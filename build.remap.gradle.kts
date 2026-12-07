plugins {
    id("net.fabricmc.fabric-loom-remap")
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

val ciLibDir = rootProject.file("libs/$mcVersion")
val localLibDir = rootProject.projectDir.parentFile.resolve("MeltTape/versions/$mcVersion/build/libs")
val journalLibDir = if (ciLibDir.isDirectory && ciLibDir.listFiles()?.isNotEmpty() == true) ciLibDir else localLibDir

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricVersion")
    modImplementation(fileTree(journalLibDir) {
        include("journal_included-*+$mcVersion.jar")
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

tasks.named<Test>("test") {
    useJUnitPlatform()
}

tasks.named<Jar>("jar") {
    from(rootProject.file("LICENSE")) {
        rename { "${it}_$archivesBaseName" }
    }
}

val exportModJar = tasks.register("exportModJar") {
    onlyIf { System.getenv("CI") == null && rootProject.projectDir.parentFile?.name == "mine-mods" }
    mustRunAfter("remapJar")
    doLast {
        val jarFile = tasks.named<org.gradle.api.tasks.bundling.AbstractArchiveTask>("remapJar").get().archiveFile.get().asFile
        if (!jarFile.exists()) {
            return@doLast
        }
        val workspaceRoot = rootProject.projectDir.parentFile
        val targets = mutableListOf(workspaceRoot.resolve("dist").resolve(mcVersion))
        val meltTapeVersionDir = workspaceRoot.resolve("MeltTape").resolve("versions").resolve(mcVersion)
        if (meltTapeVersionDir.isDirectory) {
            targets.add(meltTapeVersionDir.resolve("run").resolve("mods"))
        }
        for (targetDir in targets) {
            targetDir.mkdirs()
            targetDir.listFiles { f -> f.isFile && f.name.startsWith("$archivesBaseName-") && f.name.endsWith(".jar") }
                ?.forEach { old -> if (old.name != jarFile.name) old.delete() }
            try {
                jarFile.copyTo(targetDir.resolve(jarFile.name), overwrite = true)
                logger.lifecycle("Exported ${jarFile.name} -> ${targetDir.absolutePath}")
            } catch (ex: java.io.IOException) {
                logger.warn("Could not export ${jarFile.name} to ${targetDir.absolutePath} (is runClient open?): ${ex.message}")
            }
        }
    }
}

tasks.named("build") {
    finalizedBy(exportModJar)
}

tasks.named("test") {
    finalizedBy(exportModJar)
}
