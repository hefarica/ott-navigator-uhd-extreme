plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // The probe/profile/budget constants (Mechanics.Probe / Budget / Thermal / Decoder /
    // Conformance) live in the mechanics contract; :core:compat consumes them symbolically so
    // no value is repeated here.
    implementation(project(":core:mechanics"))
    testImplementation("junit:junit:4.13.2")
}
