import java.security.MessageDigest
plugins {
    java
}

version = "0.1.0"

// JDK 25 for the Fabric builds: $JAVA25_HOME, else macOS's java_home -v 25, else the JDK running Gradle (if it is 25+)
fun jdk25(): String {
    System.getenv("JAVA25_HOME")?.takeIf { it.isNotBlank() }?.let { return it }
    if (org.gradle.internal.os.OperatingSystem.current().isMacOsX) {
        val home = providers.exec { commandLine("/usr/libexec/java_home", "-v", "25"); isIgnoreExitValue = true }.standardOutput.asText.get().trim()
        if (home.isNotEmpty() && File(home, "bin/java").exists()) return home
    }
    return System.getProperty("java.home")
}
val isWindows = org.gradle.internal.os.OperatingSystem.current().isWindows
fun gradlew(dir: File): String = if (isWindows) dir.resolve("gradlew.bat").absolutePath else "./gradlew"

// SunNet (accounts, status, friends, parties) is shared with the mod: one copy of the source in net/src
sourceSets.main { java.srcDir(rootProject.file("net/src")) }

evaluationDependsOn(":mod")

tasks.withType(JavaCompile::class) {
    options.encoding = "UTF-8"
    options.release.set(8) // the launcher runs on the same Java 8 as the game
}

// Pack the built Sun mod inside the launcher jar; the launcher copies it into mods/ on every Play.
val modJar = project(":mod").tasks.named("remapJar")

// The 1.21.11 Fabric mod is its own Gradle build (modern/, Fabric Loom needs Gradle on Java 25; the mod targets
// Java 21). Build it with that JDK and pack its jar as /sun-client-modern.jar.
val modernDir = rootProject.file("modern")
val buildModern = tasks.register<Exec>("buildModern") {
    workingDir = modernDir
    environment("JAVA_HOME", jdk25())
    commandLine(gradlew(modernDir), "build", "-q", "--console=plain")
    if (gradle.startParameter.isOffline) args("--offline")
    inputs.dir(modernDir.resolve("src"))
    inputs.file(modernDir.resolve("build.gradle"))
    inputs.file(modernDir.resolve("gradle.properties"))
    outputs.dir(modernDir.resolve("build/libs"))
}

// The 26.4 Fabric mod (modern26/): unobfuscated Minecraft, Java 25 target, same Gradle/JDK as buildModern
val modern26Dir = rootProject.file("modern26")
val buildModern26 = tasks.register<Exec>("buildModern26") {
    workingDir = modern26Dir
    environment("JAVA_HOME", jdk25())
    commandLine(gradlew(modern26Dir), "build", "-q", "--console=plain")
    if (gradle.startParameter.isOffline) args("--offline")
    inputs.dir(modern26Dir.resolve("src"))
    inputs.file(modern26Dir.resolve("build.gradle"))
    inputs.file(modern26Dir.resolve("gradle.properties"))
    outputs.dir(modern26Dir.resolve("build/libs"))
}

// Older Fabric releases ported down from modern/ by tools/syncdown/sync.py (modern1210/ = 1.21.9 and 1.21.10).
// Not bundled (owner: keep the launcher small): SolarJars downloads them; solarAssets builds the release files.
val familyDirs = listOf("modern1210")
val buildFamilies = tasks.register("buildFamilies")
for (name in familyDirs) {
    val dir = rootProject.file(name)
    val t = tasks.register<Exec>("build_" + name) {
        workingDir = dir
        environment("JAVA_HOME", jdk25())
        commandLine(gradlew(dir), "build", "-q", "--console=plain")
        if (gradle.startParameter.isOffline) args("--offline")
        inputs.dir(dir.resolve("src"))
        inputs.dir(modernDir.resolve("src/main/resources"))
        inputs.file(dir.resolve("build.gradle"))
        inputs.file(dir.resolve("gradle.properties"))
        outputs.dir(dir.resolve("build/libs"))
    }
    buildFamilies.configure { dependsOn(t) }
}

// The 1.8.9 client on Legacy Fabric (mod-fabric/: same sources as mod/, own Gradle on Java 25, Java 8 target)
val legacyFabricDir = rootProject.file("mod-fabric")
val buildLegacyFabric = tasks.register<Exec>("buildLegacyFabric") {
    workingDir = legacyFabricDir
    environment("JAVA_HOME", jdk25())
    commandLine(gradlew(legacyFabricDir), "build", "-q", "--console=plain")
    if (gradle.startParameter.isOffline) args("--offline")
    inputs.dir(rootProject.file("mod/src/main"))
    inputs.dir(rootProject.file("net/src"))
    inputs.dir(legacyFabricDir.resolve("src"))
    inputs.file(legacyFabricDir.resolve("build.gradle"))
    outputs.dir(legacyFabricDir.resolve("build/libs"))
}

// -PnoBundledSolar: a launcher without the per-version Solar jars inside; it downloads them from the GitHub
// release (SolarJars.java). Use it once a release carries the SunClient-solar-*.jar assets (see solarAssets).
val bundleSolar = !project.hasProperty("noBundledSolar")

// The small agent that lets the game add and remove mods while it runs (agent/, passed as -javaagent)
val compileAgent = tasks.register<JavaCompile>("compileAgent") {
    source(rootProject.file("agent/src"))
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("agent/classes"))
}
val agentJar = tasks.register<Jar>("agentJar") {
    from(compileAgent)
    archiveFileName.set("sun-agent.jar")
    destinationDirectory.set(layout.buildDirectory.dir("agent"))
    manifest.attributes("Premain-Class" to "com.sunclient.agent.Agent", "Can-Redefine-Classes" to "true", "Can-Retransform-Classes" to "true")
}

tasks.processResources {
    from(agentJar)
    dependsOn(modJar, buildModern, buildModern26, buildLegacyFabric)
    if (!bundleSolar) exclude("sun-client.jar", "sun-client-legacyfabric.jar", "sun-client-modern.jar", "sun-client-26.jar", "sun-client-1.*.jar")
    from(modJar) {
        rename { "sun-client.jar" }
    }
    from(legacyFabricDir.resolve("build/libs")) {
        include("sun-client-legacyfabric-*.jar")
        exclude("*-sources.jar")
        rename { "sun-client-legacyfabric.jar" }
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

// ./gradlew :launcher:solarAssets  ->  build/release/SunClient-solar-<mc>-<loader>.jar (+ .sha256) for every version
// with a Solar build. Upload them to the GitHub release; launchers download the one an instance needs (SolarJars).
tasks.register("solarAssets") {
    group = "distribution"
    description = "Per-version Solar mod jars for a GitHub release"
    dependsOn(tasks.processResources, buildFamilies)
    doLast {
        val res = layout.buildDirectory.dir("resources/main").get().asFile
        val out = layout.buildDirectory.dir("release").get().asFile
        out.mkdirs()
        val names = mapOf("sun-client.jar" to "SunClient-solar-1.8.9-forge.jar",
                "sun-client-legacyfabric.jar" to "SunClient-solar-1.8.9-legacyfabric.jar",
                "sun-client-modern.jar" to "SunClient-solar-1.21.11-fabric.jar",
                "sun-client-26.jar" to "SunClient-solar-26.4-fabric.jar")
        // the older Fabric families are never inside the launcher: built here only for the download
        for (name in familyDirs) {
            val jar = rootProject.file(name).resolve("build/libs").listFiles { f -> f.name.matches(Regex("sun-client-1\\..*\\.jar")) && !f.name.endsWith("-sources.jar") }?.firstOrNull()
                ?: throw GradleException("Build " + name + " first (./gradlew :launcher:buildFamilies)")
            val id = jar.name.removePrefix("sun-client-").replace(Regex("-[0-9.]+\\.jar$"), "")
            val dest = out.resolve("SunClient-solar-" + id + "-fabric.jar")
            jar.copyTo(dest, overwrite = true)
            dest.resolveSibling(dest.name + ".sha256").writeText(MessageDigest.getInstance("SHA-256").digest(dest.readBytes()).joinToString("") { "%02x".format(it) } + "  " + dest.name + "\n")
        }
        for ((from, to) in names) {
            val src = res.resolve(from)
            if (!src.isFile) throw GradleException("Missing " + src + " (build without -PnoBundledSolar)")
            val dest = out.resolve(to)
            src.copyTo(dest, overwrite = true)
            val md = MessageDigest.getInstance("SHA-256")
            val hex = md.digest(dest.readBytes()).joinToString("") { "%02x".format(it) }
            out.resolve(to + ".sha256").writeText(hex + "  " + to + "\n")
            println("" + dest + "  " + hex)
        }
    }
}

tasks.jar {
    archiveBaseName.set("sun-client-launcher")
    manifest.attributes["Main-Class"] = "com.sunclient.launcher.Main"
}

// ./gradlew :launcher:app  ->  builds "Sun Client.app" and installs it into /Applications (no copy is left in build/) (macOS, bundles its own Java 17 runtime)
tasks.register<Exec>("app") {
    group = "distribution"
    description = "Packages the launcher as a macOS .app"
    dependsOn(tasks.jar)
    val jar = tasks.jar.get().archiveFile.get().asFile
    val out = layout.buildDirectory.dir("app.noindex").get().asFile
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("bash", file("packaging/build-app.sh").absolutePath, jar.absolutePath, out.absolutePath, project.version.toString())
}

// ./gradlew :launcher:windows  ->  build/windows/: "Sun Client" folder (Sun Client.exe + jlinked Java 21 for Windows)
// and SunClient-<version>-windows-x64.zip. Runs on macOS or Linux with mingw-w64. The installer is made from the folder
// with Inno Setup (packaging/windows/sunclient.iss, see .github/workflows/windows.yml).
tasks.register<Exec>("windows") {
    group = "distribution"
    description = "Packages the launcher for Windows x64 (exe + runtime + portable zip)"
    dependsOn(tasks.jar)
    val jar = tasks.jar.get().archiveFile.get().asFile
    val out = layout.buildDirectory.dir("windows").get().asFile
    environment("JAVA_RUN", File(System.getProperty("java.home"), "bin/java").absolutePath)
    commandLine("bash", file("packaging/windows/build.sh").absolutePath, jar.absolutePath, out.absolutePath, project.version.toString())
}

// ./gradlew :launcher:macZip  ->  build/release/SunClient-<version>-macos-arm64.zip of the installed Sun Client.app,
// the file the in-app updater (Updater.java) downloads on macOS. Upload it to the GitHub release with the Windows zip.
tasks.register<Exec>("macZip") {
    group = "distribution"
    description = "Zips /Applications/Sun Client.app for a GitHub release"
    dependsOn("app")
    val out = layout.buildDirectory.file("release/SunClient-${project.version}-macos-arm64.zip").get().asFile
    doFirst { out.parentFile.mkdirs(); out.delete() }
    commandLine("/usr/bin/ditto", "-c", "-k", "--norsrc", "--noextattr", "--noacl", "--keepParent", "/Applications/Sun Client.app", out.absolutePath)
}

// ./gradlew :launcher:macDmg  ->  build/release/SunClient-<version>-macos-arm64.dmg: the drag-to-Applications disk image
// people download (packaging/macos/make-dmg.sh). The .zip stays on releases for the in-app updater.
tasks.register<Exec>("macDmg") {
    group = "distribution"
    description = "Disk image of /Applications/Sun Client.app for a GitHub release"
    dependsOn("app")
    val out = layout.buildDirectory.file("release/SunClient-${project.version}-macos-arm64.dmg").get().asFile
    doFirst { out.parentFile.mkdirs() }
    commandLine("bash", file("packaging/macos/make-dmg.sh").absolutePath, "/Applications/Sun Client.app", out.absolutePath)
}
