import java.security.MessageDigest

plugins {
    id("java")
    application
    id("com.github.johnrengelman.shadow") version "8.1.1"
    id("maven-publish")
}
group = "com.tonic.ui"
version = "26.0-SNAPSHOT"

val releaseNotes = """
# New Features
- One debugger for JStudio's own VM and for other running programs
- Live: trace method calls, scan and edit values, record with Flight Recorder, capture classes as they load
- Rename while connected to a running program
- Type hierarchy, implementations and super methods
- Export the source of all classes, import and export ProGuard, Tiny v2 and SRG mappings
- Command line can decompile and query
- Scripts in JavaScript or Groovy share the same helpers
- Panels dock anywhere or move to their own window, all commands in one searchable list

# Cleanup & Bug Fixes
- Slow work runs in the background, slow decompiles show a spinner
- Hidden characters are escaped in the bytecode, SSA, AST and LLVM views
- Updated to YABR 2.0.0 with many decompiler fixes
- Shorter README, command line guide
""".trim()

// Publish the regular (thin) jar to Maven Local so external plugins (e.g. JSAIPlugin) can compile against the
// JStudio API. NOT the shadow fat jar - plugins get com.tonic.* classes only; the host supplies deps at runtime.
publishing {
    publications {
        create<MavenPublication>("jstudio") {
            // Just the regular thin jar (the shadow fat jar shares the null classifier and would collide).
            artifact(tasks.named("jar"))
        }
    }
}

// The debugger reads the local variables of another JVM by their slots, which only this package of the JDK can do.
val debuggerAccess = "jdk.jdi/com.sun.tools.jdi"

application {
    mainClass.set("com.tonic.ui.JStudio")
    applicationDefaultJvmArgs = listOf("--add-opens", "$debuggerAccess=ALL-UNNAMED")
}

repositories {
    mavenLocal()
    mavenCentral()
    maven { url = uri("https://www.jitpack.io") }
}

configurations.all {
    resolutionStrategy.cacheChangingModulesFor(0, "seconds")
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.9.1"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.8.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.8.0")

    implementation("com.formdev:flatlaf:3.2.5")
    implementation("com.fifesoft:rsyntaxtextarea:3.3.4")
    implementation("com.fifesoft:autocomplete:3.3.1")
    implementation("org.tinyjee.jgraphx:jgraphx:3.4.1.3")

    compileOnly("org.projectlombok:lombok:1.18.30")
    annotationProcessor("org.projectlombok:lombok:1.18.30")

    implementation("com.github.javaparser:javaparser-core:3.25.5")

    //implementation("com.tonic:YABR:1.0.1")
    implementation("com.github.Tonic-Box:YABR:0de0cade16")

    // CLI dependencies
    implementation("info.picocli:picocli:4.7.5")
    annotationProcessor("info.picocli:picocli-codegen:4.7.5")
    implementation("org.jline:jline:3.25.0")

    // Groovy for DSL support
    implementation("org.apache.groovy:groovy:4.0.15")

    // JSON parsing for theme configuration
    implementation("com.google.code.gson:gson:2.10.1")

    // Live JVM debugging client (attach + protocol to the pure-Java agent)
    implementation(project(":live-client"))
    implementation(project(":live-debug"))
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(11))
    }
}

allprojects {
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        mustRunAfter(":checkRelease")
    }
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("--add-opens", "$debuggerAccess=ALL-UNNAMED")
    systemProperty("java.util.prefs.PreferencesFactory", "com.tonic.util.MemoryPreferencesFactory")
    systemProperty("user.home", temporaryDir.resolve("home").path)
}



// ============================================================================
// JStudio Live agent (pure-Java java.lang.instrument): an arch-independent jar bundled in JStudio.jar and
// loaded into a target JVM via attach. Built by the :live-agent module and staged here for packaging.
// ============================================================================
sourceSets["main"].resources.srcDir(layout.buildDirectory.dir("native-resources"))

// Bundle the Java agent jar at agent/live-agent.bin (non-.jar name so the shadow plugin doesn't unpack it).
// JStudio extracts and loads it via java.lang.instrument at attach time.
val stageJavaAgent by tasks.registering(Copy::class) {
    group = "build"
    description = "Stages the pure-Java fallback Live agent jar for bundling."
    from(project(":live-agent").tasks.named("jar"))
    into(layout.buildDirectory.dir("native-resources/agent"))
    // Bundle under a non-.jar extension: the shadow plugin unpacks nested *.jar resources when merging.
    // JStudio extracts this back to a real .jar at runtime.
    rename { "live-agent.bin" }
}

tasks.named<Copy>("processResources") {
    dependsOn(stageJavaAgent)
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "com.tonic.ui.JStudio"
        attributes["Implementation-Version"] = project.version.toString()
        attributes["Add-Opens"] = debuggerAccess
    }
}

tasks.shadowJar {
    archiveBaseName.set("JStudio")
    archiveClassifier.set("")
    archiveVersion.set("")
    manifest {
        attributes["Main-Class"] = "com.tonic.ui.JStudio"
        attributes["Implementation-Version"] = project.version.toString()
        attributes["Add-Opens"] = debuggerAccess
    }
}

// Emits build/libs/JStudio.jar.sha256 (sha256sum format) next to the shadow jar, for the
// self-update integrity check. Upload both files as release assets.
val shadowJarChecksum by tasks.registering {
    val shadowJar = tasks.shadowJar
    dependsOn(shadowJar)
    val jarFile = shadowJar.flatMap { it.archiveFile }
    val checksumFile = layout.buildDirectory.file("libs/JStudio.jar.sha256")
    inputs.file(jarFile)
    outputs.file(checksumFile)
    doLast {
        val jar = jarFile.get().asFile
        val digest = MessageDigest.getInstance("SHA-256")
        jar.inputStream().use { input ->
            val buffer = ByteArray(16384)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        checksumFile.get().asFile.writeText("$hex  ${jar.name}\n")
    }
}

tasks.shadowJar {
    finalizedBy(shadowJarChecksum)
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

fun outputOf(vararg command: String): String = providers.exec { commandLine(*command) }.standardOutput.asText.get().trim()

val releaseTag = version.toString().removeSuffix("-SNAPSHOT")

val checkRelease by tasks.registering {
    group = "release-pipeline"
    description = "Checks that the version is new and that everything is committed and pushed"
    doLast {
        val appVersion = Regex("APP_VERSION = \"(.*)\"").find(file("src/main/java/com/tonic/ui/JStudio.java").readText())?.groupValues?.get(1)
        if (appVersion != "$releaseTag.0") {
            throw GradleException("build.gradle.kts has version $version, but APP_VERSION in JStudio.java is $appVersion")
        }

        val released = outputOf("git", "ls-remote", "--tags", "--refs", "origin").lines().mapNotNull { Regex("refs/tags/(\\d+)").find(it)?.groupValues?.get(1)?.toInt() }.maxOrNull() ?: 0
        if (releaseTag.substringBefore('.').toInt() <= released) {
            throw GradleException("Version $released is already released. The updater compares only the first number, so the next version is ${released + 1}.0")
        }

        if (outputOf("git", "status", "--porcelain").isNotEmpty()) {
            throw GradleException("There are changes that are not committed")
        }
        if (outputOf("git", "ls-remote", "origin", "refs/heads/main").substringBefore('\t') != outputOf("git", "rev-parse", "HEAD")) {
            throw GradleException("The current commit is not the one on GitHub's main branch, push or pull first")
        }

        if (providers.exec { commandLine("gh", "auth", "status"); isIgnoreExitValue = true }.result.get().exitValue != 0) {
            throw GradleException("The GitHub CLI is not logged in, run: gh auth login")
        }
    }
}

tasks.register("buildRelease") {
    group = "release-pipeline"
    description = "Runs the tests and builds JStudio.jar with its checksum"
    dependsOn(allprojects.map { it.absoluteProjectPath("check") }, shadowJarChecksum)
}

tasks.register("publishRelease") {
    group = "release-pipeline"
    description = "Creates a GitHub release with JStudio.jar, its checksum and the release notes of this file"
    dependsOn(checkRelease, "buildRelease")
    doLast {
        exec {
            commandLine("gh", "release", "create", releaseTag, "build/libs/JStudio.jar", "build/libs/JStudio.jar.sha256", "--target", outputOf("git", "rev-parse", "HEAD"), "--title", "v$releaseTag", "--notes-file", "-", "--latest")
            standardInput = releaseNotes.byteInputStream()
        }
    }
}

tasks.register<JavaExec>("runCli") {
    description = "Run JStudio CLI"
    group = "application"
    mainClass.set("com.tonic.cli.HeadlessRunner")
    classpath = sourceSets["main"].runtimeClasspath
    standardInput = System.`in`
}

configurations.all {
    resolutionStrategy {
        cacheChangingModulesFor(0, "seconds")
        cacheDynamicVersionsFor(0, "seconds")
    }
}

tasks.register("refreshDependencies") {
    description = "Force refresh all dependencies"
    group = "build"
    doLast {
        configurations.all {
            resolutionStrategy.cacheChangingModulesFor(0, "seconds")
        }
        println("Dependencies will be refreshed on next build")
    }
}
