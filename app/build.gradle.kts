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
        // Play Store id of the real app. Fixed for good once published. The code package (namespace) stays as is.
        applicationId = "zerchicken.lightlock"
        minSdk = 26
        targetSdk = 36
        // CI builds number themselves so that each one is an update of the previous one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        // Shown in the app and written in every session header; names the GitHub release. Bumped by hand,
        // 1.0, 1.1, 1.2... (no 2.0 without the owner's say-so), see CHANGELOG.md.
        versionName = "1.3"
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
        // The Google Play upload key. It never enters the repository: the CI decodes it from a secret and
        // points these variables at it. Without them, release builds stay unsigned (never fall back to the
        // debug key: the first upload to Play would register it as the upload key).
        val uploadKeystore = System.getenv("LIGHTLOCK_KEYSTORE")
        if (uploadKeystore != null && file(uploadKeystore).exists()) {
            create("release") {
                storeFile = file(uploadKeystore)
                storePassword = System.getenv("LIGHTLOCK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LIGHTLOCK_KEY_ALIAS")
                keyPassword = System.getenv("LIGHTLOCK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Shrinks code and resources: a lighter app. Play signs and ships the bundle built from this.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // The release build (same shrinking) signed with the public debug key: installable over the debug
        // build, to try what Play will ship before uploading it. Never uploaded to Play.
        create("minified") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    // English is the base language, French is the only translation: the libraries' other languages are left out.
    androidResources {
        localeFilters += listOf("en", "fr")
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
    //  - normal: the real app, only what users get (the Play Store id, no suffix).
    //  - dev: everything in normal plus the test tooling (recorder, cases, routes, automatic run).
    //    Its id ends in ".dev", so it sits next to the real app. (Before 0.23 it kept the original id
    //    "io.github.zerchicken.lightlock": that old install is a separate app and can be removed.)
    flavorDimensions += "edition"
    productFlavors {
        create("normal") {
            dimension = "edition"
        }
        create("dev") {
            dimension = "edition"
            applicationIdSuffix = ".dev"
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
