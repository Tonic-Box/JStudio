plugins {
    id("java-library")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(11))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Shares the messages and the value parser with the client.
    implementation(project(":live-client"))
    testImplementation(platform("org.junit:junit-bom:5.9.1"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

// The tests load the finished jar into JVMs of their own.
tasks.test {
    useJUnitPlatform()
    dependsOn(tasks.jar)
    systemProperty("agent.jar", tasks.jar.get().archiveFile.get().asFile.absolutePath)
}

// The agent jar is loaded into a target JVM, so it must bring everything it needs: live-client is unpacked into it.
tasks.jar {
    archiveBaseName.set("live-agent")
    // Build the project dependencies (live-client.jar) before unpacking them into the agent jar.
    dependsOn(configurations["runtimeClasspath"])
    manifest {
        attributes(
            "Agent-Class" to "com.tonic.live.agent.JavaAgent",
            "Premain-Class" to "com.tonic.live.agent.JavaAgent",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true"
        )
    }
    from({
        configurations["runtimeClasspath"].filter { it.name.endsWith("jar") }.map { zipTree(it) }
    })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
