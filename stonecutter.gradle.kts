plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "26.3"

tasks.register("chiseledBuild") {
    group = "project"
    dependsOn(stonecutter.tasks.named("build").map { it.values })
}

tasks.register("chiseledTest") {
    group = "project"
    dependsOn(stonecutter.tasks.named("test").map { it.values })
}

tasks.register("chiseledClean") {
    group = "project"
    dependsOn(stonecutter.tasks.named("clean").map { it.values })
}
