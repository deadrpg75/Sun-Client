plugins {
    java
}

version = "0.3.0"

evaluationDependsOn(":mod")

tasks.withType(JavaCompile::class) {
    options.encoding = "UTF-8"
    options.release.set(8) // the launcher runs on the same Java 8 as the game
}

// Pack the built Vortex mod inside the launcher jar; the launcher copies it into mods/ on every Play.
val modJar = project(":mod").tasks.named("remapJar")
tasks.processResources {
    dependsOn(modJar)
    from(modJar) {
        rename { "vortex-mod.jar" }
    }
}

tasks.jar {
    archiveBaseName.set("vortex-launcher")
    manifest.attributes["Main-Class"] = "com.vortexclient.launcher.Main"
}
