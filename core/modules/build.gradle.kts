plugins {
    // java-library so the public API type from :core:compat (DeviceProfile) is visible to
    // consumers of the registry.
    `java-library`
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // The registry reads the device verdict and the persisted flags from the profile; it makes
    // no compatibility decision of its own. Both sides are plain Kotlin/JVM.
    api(project(":core:compat"))
    testImplementation("junit:junit:4.13.2")
}
