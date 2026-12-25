import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What the phone's app, its widget and the watch's app share: the model, what it saves, the alarms, and the colors
// and layout of the grid.
plugins {
    id("com.android.library")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "dev.timeblock.shared"
    compileSdk = 36
    defaultConfig { minSdk = 26 }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core"))

    val composeBom = platform("androidx.compose:compose-bom:2025.09.00")
    api(composeBom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    // Stand-ins for the SF Symbols activities name (see Symbols.kt); R8 drops the unused ones from a release build.
    api("androidx.compose.material:material-icons-extended:1.7.8")
    api("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.2")
    implementation("androidx.core:core-ktx:1.16.0")
}
