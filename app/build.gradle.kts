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
        versionName = "0.20"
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

    // Leftovers of the libraries' own build that nothing reads at run time: version stamps for the IDE, the
    // coroutines debug agent's probes, Kotlin's compiler metadata. Kept on purpose: META-INF/services (the
    // coroutines main dispatcher is found through it) and the libraries' licence texts (Apache 2.0 asks for them).
    packaging {
        resources {
            excludes += setOf("META-INF/*.version", "DebugProbesKt.bin", "**/*.kotlin_builtins")
        }
    }

    // Two editions of the same app (src/main is shared by both):
    //  - normal: the real app, only what users get. It has its own application id, so it can sit next to dev.
    //  - dev: everything in normal plus the test tooling (recorder, cases, routes, automatic run).
    //    It keeps the original application id and service name, so a phone that already runs the
    //    test build updates in place and keeps its sessions, case notes and accessibility authorization.
    flavorDimensions += "edition"
    productFlavors {
        create("normal") {
            dimension = "edition"
            applicationIdSuffix = ".normal"
        }
        create("dev") {
            dimension = "edition"
            versionNameSuffix = "-dev"
        }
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
    // Dev edition only. Pure-Kotlin JSON tree parsing (cases.json, auto.json, local case state);
    // no compiler plugin, no network.
    "devImplementation"(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
