plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // The architecture guard needs to know where the sources are.
    systemProperty(
        "port.src.root",
        layout.projectDirectory.dir("src/main/kotlin").asFile.absolutePath,
    )
}
