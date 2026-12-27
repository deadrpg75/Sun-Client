plugins { application }

group = "com.sunclient"
version = "1.0.0"

repositories { mavenCentral() }

java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }

dependencies {
    implementation("io.netty:netty-codec-http:4.2.22.Final")
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("com.google.code.gson:gson:2.15.0")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testImplementation("io.zonky.test:embedded-postgres:2.2.3")
    testRuntimeOnly("io.zonky.test.postgres:embedded-postgres-binaries-darwin-arm64v8:18.7.0")
    testRuntimeOnly("io.zonky.test.postgres:embedded-postgres-binaries-linux-amd64:18.7.0")
}

application { mainClass.set("com.sunclient.server.Main") }

tasks.test {
    useJUnitPlatform { excludeTags("load") }
    testLogging { events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// ./gradlew loadTest -Pplayers=1000 -Pseconds=30
tasks.register<Test>("loadTest") {
    useJUnitPlatform { includeTags("load") }
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    systemProperty("players", findProperty("players") ?: "1000")
    systemProperty("seconds", findProperty("seconds") ?: "30")
    maxHeapSize = "2g"
    outputs.upToDateWhen { false }
    testLogging { showStandardStreams = true }
}
