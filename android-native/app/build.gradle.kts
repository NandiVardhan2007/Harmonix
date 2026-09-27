plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.nandu.harmonix"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nandu.harmonix"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "1.8.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    // Release signing is driven entirely by environment variables so no keystore or
    // secret ever lives in the repo. CI (release.yml) decodes a base64 keystore secret
    // to $KEYSTORE_PATH and passes the passwords; a local release build without these
    // env vars falls back to the debug signing config so `assembleRelease` still runs.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val hasReleaseKeystore = !keystorePath.isNullOrBlank() && file(keystorePath).exists()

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
            // No applicationIdSuffix: debug and release share the package
            // `com.nandu.harmonix` so the single google-services.json client
            // matches both variants. (Re-add a `.debug` suffix only if you also
            // register a second Android app for it in the Firebase console.)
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
        // Media3/ExoPlayer's player, session and queue APIs are all annotated
        // @UnstableApi; using them is intentional and unavoidable for a music
        // player, so this opt-in check is downgraded from an error rather than
        // scattering @OptIn across every call site. All other lint checks stay
        // strict and still fail the CI build.
        disable += "UnsafeOptInUsageError"
        abortOnError = true
        warningsAsErrors = false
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
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.documentfile)
    debugImplementation(libs.androidx.ui.tooling)

    // DI — Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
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

    // Images
    implementation(libs.coil.compose)

    // Storage + palette + permissions
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.accompanist.permissions)

    // YouTube extraction
    implementation(libs.newpipeextractor)

    // Firebase Auth (Google + email/password) + Credential Manager for Google Sign-In
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)

    // Java 8+ desugaring (for NewPipe on minSdk 24)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")
}
