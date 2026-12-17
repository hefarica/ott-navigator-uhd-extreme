plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // The QoE API is pure Kotlin/JVM: no Android, no SDK, no external QoE library. JUnit is the
    // only test dependency (same 4.13.2 the other Kotlin/JVM modules use).
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // The architecture guard has to know where the main sources are so it can prove that the
    // module never imports android.* / androidx.*.
    systemProperty(
        "qoe.api.src.root",
        layout.projectDirectory.dir("src/main/kotlin").asFile.absolutePath,
    )
}
