import org.apache.commons.lang3.SystemUtils

plugins {
    java
    id("gg.essential.loom") version "0.10.0.+"
    id("dev.architectury.architectury-pack200") version "0.1.3"
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

val modid = "vortex"
group = "com.vortexclient"
version = "0.4.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(8))
}

loom {
    launchConfigs {
        "client" {
            property("mixin.debug", "true")
            arg("--tweakClass", "org.spongepowered.asm.launch.MixinTweaker")
        }
    }
    runConfigs {
        "client" {
            // LWJGL 2 must NOT run with -XstartOnFirstThread on macOS.
            if (SystemUtils.IS_OS_MAC_OSX) {
                vmArgs.remove("-XstartOnFirstThread")
            }
        }
        remove(getByName("server"))
    }
    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
        mixinConfig("mixins.$modid.json", "mixins.$modid.gui.json", "mixins.$modid.optifine.json", "mixins.$modid.retina.json", "mixins.$modid.mods.json")
    }
    mixin {
        defaultRefmapName.set("mixins.$modid.refmap.json")
    }
}

// Mixin in dev needs resources and classes in the same directory.
sourceSets.main {
    java.srcDir(rootProject.file("net/src"))
    java.srcDir("src/forge/java")          // Forge entry point, platform and event bridge (Legacy Fabric: ../mod-fabric)
    output.setResourcesDir(sourceSets.main.flatMap { it.java.classesDirectory })
}

repositories {
    mavenCentral()
    maven("https://repo.spongepowered.org/maven/")
}

val shadowImpl: Configuration by configurations.creating {
    configurations.implementation.get().extendsFrom(this)
}

dependencies {
    minecraft("com.mojang:minecraft:1.8.9")
    mappings("de.oceanlabs.mcp:mcp_stable:22-1.8.9")
    forge("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9")

    shadowImpl("org.spongepowered:mixin:0.7.11-SNAPSHOT") { isTransitive = false }
    annotationProcessor("org.spongepowered:mixin:0.8.5-SNAPSHOT")
}

tasks.withType(JavaCompile::class) {
    options.encoding = "UTF-8"
}

tasks.withType(org.gradle.jvm.tasks.Jar::class) {
    archiveBaseName.set(modid)
    manifest.attributes.run {
        this["FMLCorePluginContainsFMLMod"] = "true"
        this["ForceLoadAsMod"] = "true"
        this["TweakClass"] = "org.spongepowered.asm.launch.MixinTweaker"
        // The GUI theme config is optional: if another mod loads a target class first, it is skipped instead of crashing.
        this["MixinConfigs"] = "mixins.$modid.json,mixins.$modid.gui.json,mixins.$modid.optifine.json,mixins.$modid.retina.json,mixins.$modid.mods.json"
    }
}

tasks.jar {
    archiveClassifier.set("without-deps")
    destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
}

tasks.shadowJar {
    destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
    archiveClassifier.set("non-obfuscated-with-deps")
    configurations = listOf(shadowImpl)
}

val remapJar by tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar") {
    archiveClassifier.set("")
    from(tasks.shadowJar)
    input.set(tasks.shadowJar.get().archiveFile)
}

tasks.assemble.get().dependsOn(remapJar)

// ./gradlew :mod:installMod  -> copies the mod into the launcher's mods folder (the launcher also does this itself).
tasks.register<Copy>("installMod") {
    dependsOn(remapJar)
    val home = System.getProperty("user.home")
    val base = if (SystemUtils.IS_OS_MAC_OSX) "$home/Library/Application Support/VortexClient" else "$home/.vortexclient"
    val modsDir = file("$base/game/mods")
    doFirst {
        modsDir.mkdirs()
        modsDir.listFiles { f -> f.name.startsWith("$modid-") && f.name.endsWith(".jar") }?.forEach { it.delete() }
    }
    from(remapJar.archiveFile)
    into(modsDir)
    rename { "vortex-mod.jar" }
}
