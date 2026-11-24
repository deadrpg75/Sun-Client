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

// ./gradlew :launcher:app  ->  launcher/build/app.noindex/Vortex Client.app (".noindex" keeps Spotlight/Launchpad from listing a second copy) (macOS, bundles its own Java 17 runtime)
tasks.register<Exec>("app") {
    group = "distribution"
    description = "Packages the launcher as a macOS .app"
    dependsOn(tasks.jar)
    val jar = tasks.jar.get().archiveFile.get().asFile
    val out = layout.buildDirectory.dir("app.noindex").get().asFile
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("bash", file("packaging/build-app.sh").absolutePath, jar.absolutePath, out.absolutePath, project.version.toString())
}
