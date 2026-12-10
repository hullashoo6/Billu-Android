import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Pure-Kotlin engine: Hindi language understanding, policy, context, calculation.
// No Android dependency, so it is fast to unit-test on any JVM and can later be
// reused by on-device or cloud intelligence layers without change.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    // Corpus reports are written here so CI can archive them.
    systemProperty("corpus.report.dir", layout.buildDirectory.dir("reports/corpus").get().asFile.absolutePath)
    testLogging {
        events("failed")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
