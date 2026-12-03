import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.zerchicken.lightlock"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.zerchicken.lightlock"
        minSdk = 26
        targetSdk = 36
        // CI builds number themselves so that each one is an update of the previous one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        // Shown in the app and written in every session header. Bumped by hand, see CHANGELOG.md.
        versionName = "0.1"
    }

    // Public debug key, committed on purpose: every CI build gets the same signature, so
    // installing a new build keeps the app's data and accessibility authorization.
    // A real release will use a private key kept out of the repository.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// No networking, analytics or crash-reporting library may ever be added here.
// The CI fails the build if the APK declares any network permission.
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.runtime.saveable)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    // Pure-Kotlin JSON tree parsing only (cases.json, local case state); no compiler plugin, no network.
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
