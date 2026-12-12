plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Emit Java 17 bytecode on any JDK >= 17, so the build does not require a specific JDK to be
// installed and the Android modules (also Java 17) can consume these modules.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":tuner"))
    api(project(":instruments"))
    api(project(":metronome"))
    testImplementation(libs.junit)
}
