import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// TimeBlockKit in Kotlin: plain JVM code, no Android, so it's tested on the JVM and the app depends on it as is.
// It's held to Java 8's library: Android's lint doesn't look in here, and what's newer isn't there on Android 8 to 13.
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) }
    target.compilations.named("main") {
        compileTaskProvider.configure { compilerOptions.freeCompilerArgs.add("-Xjdk-release=8") }
    }
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    // The fixtures the Swift tests read too; `-PwriteFixtures` writes this app's again.
    systemProperty("fixtures", rootDir.resolve("../fixtures").absolutePath)
    if (project.hasProperty("writeFixtures")) systemProperty("writeFixtures", "true")
    outputs.upToDateWhen { !project.hasProperty("writeFixtures") }
}
