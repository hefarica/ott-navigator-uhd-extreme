plugins {
    // java-library so the public API types from :core:compat (DeviceProfile) and
    // :core:mechanics (the fallback threshold) are visible to consumers.
    `java-library`
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // :core:player consumes the resolved DeviceProfile as data only and never makes a
    // compatibility decision. Both dependencies are plain Kotlin/JVM; no Android type and no
    // player SDK reaches this module.
    api(project(":core:compat"))
    api(project(":core:mechanics"))
    testImplementation("junit:junit:4.13.2")
}
