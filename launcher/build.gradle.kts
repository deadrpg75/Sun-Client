plugins {
    java
}

version = "0.5.0"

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

// The 1.21.11 Fabric mod is its own Gradle build (modern/, Fabric Loom needs Gradle on Java 25; the mod targets
// Java 21). Build it with that JDK and pack its jar as /sun-client-modern.jar.
val modernDir = rootProject.file("modern")
val buildModern = tasks.register<Exec>("buildModern") {
    workingDir = modernDir
    val jdk25 = providers.exec { commandLine("/usr/libexec/java_home", "-v", "25"); isIgnoreExitValue = true }.standardOutput.asText.map { it.trim() }
    environment("JAVA_HOME", jdk25.get())
    commandLine("./gradlew", "build", "-q", "--console=plain")
    inputs.dir(modernDir.resolve("src"))
    inputs.file(modernDir.resolve("build.gradle"))
    inputs.file(modernDir.resolve("gradle.properties"))
    outputs.dir(modernDir.resolve("build/libs"))
}

// The 26.3 Fabric mod (modern26/): unobfuscated Minecraft, Java 25 target, same Gradle/JDK as buildModern
val modern26Dir = rootProject.file("modern26")
val buildModern26 = tasks.register<Exec>("buildModern26") {
    workingDir = modern26Dir
    val jdk25 = providers.exec { commandLine("/usr/libexec/java_home", "-v", "25"); isIgnoreExitValue = true }.standardOutput.asText.map { it.trim() }
    environment("JAVA_HOME", jdk25.get())
    commandLine("./gradlew", "build", "-q", "--console=plain")
    inputs.dir(modern26Dir.resolve("src"))
    inputs.file(modern26Dir.resolve("build.gradle"))
    inputs.file(modern26Dir.resolve("gradle.properties"))
    outputs.dir(modern26Dir.resolve("build/libs"))
}

tasks.processResources {
    dependsOn(modJar, syncDefaultInstance, buildModern, buildModern26)
    from(modJar) {
        rename { "sun-client.jar" }
    }
    from(modernDir.resolve("build/libs")) {
        include("sun-client-modern-*.jar")
        exclude("*-sources.jar")
        rename { "sun-client-modern.jar" }
    }
    from(modern26Dir.resolve("build/libs")) {
        include("sun-client-26-*.jar")
        exclude("*-sources.jar")
        rename { "sun-client-26.jar" }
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
