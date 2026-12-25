import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The Wear OS app: the day on a watch, with its tile and complication. It keeps its own data.
plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "dev.timeblock.wear"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.timeblock"
        minSdk = 30
        targetSdk = 36
        // Google Play tells the watch's app from the phone's, which has the same id, by its version code.
        versionCode = 1_000_001
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))

    implementation("androidx.wear.compose:compose-foundation:1.5.6")
    implementation("androidx.wear.compose:compose-material3:1.5.6")
    implementation("androidx.activity:activity-compose:1.10.1")
    // The system's voice and keyboard input, and the dimmed screen.
    implementation("androidx.wear:wear-input:1.2.0")
    implementation("androidx.wear:wear:1.3.0")
    // It brings one too old for asking leave to notify, which lint won't let into a release.
    implementation("androidx.fragment:fragment:1.8.9")

    implementation("androidx.wear.tiles:tiles:1.5.0")
    implementation("androidx.wear.protolayout:protolayout:1.3.0")
    implementation("androidx.wear.watchface:watchface-complications-data-source:1.2.1")
    implementation("com.google.guava:guava:33.4.8-android")

    // Draws the screens on the computer, to look at.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
