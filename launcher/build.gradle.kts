plugins {
    java
}

version = "0.4.0"

// SunNet (accounts, status, friends, parties) is shared with the mod: one copy of the source in net/src
sourceSets.main { java.srcDir(rootProject.file("net/src")) }

evaluationDependsOn(":mod")

tasks.withType(JavaCompile::class) {
    options.encoding = "UTF-8"
    options.release.set(8) // the launcher runs on the same Java 8 as the game
}

// Pack the built Vortex mod inside the launcher jar; the launcher copies it into mods/ on every Play.
val modJar = project(":mod").tasks.named("remapJar")

// The default "Max FPS" instance new users get mirrors the owner's "Final" instance: copy its settings in on
// every build (does nothing on machines without that instance). See tools/default-instance/sync.py.
val syncDefaultInstance = tasks.register<Exec>("syncDefaultInstance") {
    commandLine("python3", rootProject.file("tools/default-instance/sync.py").absolutePath)
    isIgnoreExitValue = true
    outputs.upToDateWhen { false }
}

tasks.processResources {
    dependsOn(modJar, syncDefaultInstance)
    from(modJar) {
        rename { "sun-client.jar" }
    }
}

tasks.jar {
    archiveBaseName.set("sun-client-launcher")
    manifest.attributes["Main-Class"] = "com.vortexclient.launcher.Main"
}

// ./gradlew :launcher:app  ->  builds "Vortex Client.app" and installs it into /Applications (no copy is left in build/) (macOS, bundles its own Java 17 runtime)
tasks.register<Exec>("app") {
    group = "distribution"
    description = "Packages the launcher as a macOS .app"
    dependsOn(tasks.jar)
    val jar = tasks.jar.get().archiveFile.get().asFile
    val out = layout.buildDirectory.dir("app.noindex").get().asFile
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("bash", file("packaging/build-app.sh").absolutePath, jar.absolutePath, out.absolutePath, project.version.toString())
}
