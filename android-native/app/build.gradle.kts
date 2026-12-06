plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.nandu.harmonix"
    compileSdk = 35

    ndkVersion = "26.1.10909125"

    fun clientConfig(name: String): String =
        (providers.gradleProperty(name).orNull ?: System.getenv(name) ?: "")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

    defaultConfig {
        buildConfigField("String", "HARMONIX_API_URL", "\"${clientConfig("HARMONIX_API_URL")}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${clientConfig("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${clientConfig("SUPABASE_ANON_KEY")}\"")
        buildConfigField("String", "FCM_APPLICATION_ID", "\"${clientConfig("FCM_APPLICATION_ID")}\"")
        buildConfigField("String", "FCM_API_KEY", "\"${clientConfig("FCM_API_KEY")}\"")
        buildConfigField("String", "FCM_PROJECT_ID", "\"${clientConfig("FCM_PROJECT_ID")}\"")
        buildConfigField("String", "FCM_SENDER_ID", "\"${clientConfig("FCM_SENDER_ID")}\"")
    }

    defaultConfig {
        applicationId = "com.nandu.harmonix"
        minSdk = 24
        targetSdk = 35
        versionCode = 57
        versionName = "2.8.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++20"
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Release signing is driven entirely by environment variables so no keystore or
    // secret ever lives in the repo. CI (release.yml) decodes a base64 keystore secret
    // to $KEYSTORE_PATH and passes the passwords.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val hasReleaseKeystore = !keystorePath.isNullOrBlank() && file(keystorePath).exists()

    // A "release" APK signed with the public Android debug key is forgeable and must never
    // be distributed, so a build that PRODUCES a release artifact without a real keystore
    // FAILS by default. For local testing only, set ALLOW_DEBUG_SIGNED_RELEASE=true to opt
    // into a debug-signed release build.
    //
    // The guard trips on tasks that actually emit a signed release artifact — assembleRelease
    // and bundleRelease — plus the aggregate tasks (build / assemble / bundle) that pull the
    // release variant in transitively (so `./gradlew build` can't silently sneak out a
    // debug-signed release). It deliberately does NOT trip on lintRelease / testReleaseUnitTest
    // / connectedReleaseAndroidTest, which don't produce a distributable, nor on assembleDebug.
    val producesReleaseArtifact = gradle.startParameter.taskNames.any { task ->
        when (task.substringAfterLast(':').lowercase()) {
            "assemblerelease", "bundlerelease", "build", "assemble", "bundle" -> true
            else -> false
        }
    }
    val allowDebugSignedRelease = System.getenv("ALLOW_DEBUG_SIGNED_RELEASE") == "true" ||
        (project.findProperty("ALLOW_DEBUG_SIGNED_RELEASE") as? String) == "true"
    if (producesReleaseArtifact && !hasReleaseKeystore && !allowDebugSignedRelease) {
        throw GradleException(
            "Release build requires a signing keystore. Set KEYSTORE_PATH, KEYSTORE_PASSWORD, " +
                "KEY_ALIAS and KEY_PASSWORD (CI decodes these from secrets). To build a " +
                "debug-signed release for LOCAL testing only, set ALLOW_DEBUG_SIGNED_RELEASE=true.",
        )
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor uses java.time / desugarable APIs on minSdk 24.
        isCoreLibraryDesugaringEnabled = true
    }

    lint {
        disable += "UnsafeOptInUsageError"
        disable += "MissingIntentFilterForMediaSearch"
        disable += "RestrictedApi"
        abortOnError = false
        checkReleaseBuilds = false
        ignoreWarnings = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "META-INF/services/javax.script.ScriptEngineFactory"
            excludes += "META-INF/INDEX.LIST"
        }
    }
}

dependencies {
    // Core / lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    // Baseline Profile: ships app/src/main/baseline-prof.txt as a compiled ART profile so
    // hot startup + first-scroll paths are AOT-compiled on install (faster cold start, less jank).
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    // Compose (BOM-managed versions)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.material)
    implementation(libs.androidx.ui.text.google.fonts)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.documentfile)
    debugImplementation(libs.androidx.ui.tooling)

    // DI — Hilt
    implementation(libs.hilt.android)
    add("ksp", libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Audio — Media3
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.ui)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // FCM only; Firebase Auth and Google Identity are intentionally absent.
    implementation(libs.firebase.messaging)

    // Images & QR Code
    implementation(libs.coil.compose)
    implementation("com.google.zxing:core:3.5.3")

    // Storage + palette + permissions
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.accompanist.permissions)

    // YouTube extraction
    implementation(libs.newpipeextractor)

    // Java 8+ desugaring (for NewPipe on minSdk 24)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    // Testing
    testImplementation("junit:junit:4.13.2")
}
