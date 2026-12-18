// AGP 9 compiles Kotlin itself (built-in Kotlin), so there is no kotlin-android plugin.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.fitbuddy"
    compileSdk {
        // Compose 1.13 requires the 37.1 minor SDK.
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.fitbuddy"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Where optional exercise media is hosted (any static storage or CDN). Empty means
        // the app ships without remote media and shows its bundled illustrations only.
        // Set with -Pfitbuddy.mediaBaseUrl=https://... or in gradle.properties.
        val mediaBaseUrl = providers.gradleProperty("fitbuddy.mediaBaseUrl").orElse("").get()
        buildConfigField("String", "MEDIA_BASE_URL", "\"$mediaBaseUrl\"")
    }

    androidResources {
        // English only for now; drops translated strings bundled by libraries.
        localeFilters += listOf("en")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Debug key until a release keystore exists, so release builds can be
            // installed locally for size and startup measurements.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Device animations off during instrumented tests. The looping exercise animations
        // would otherwise keep Compose busy forever; with animations off they show a still frame.
        animationsDisabled = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    // Parses the bundled exercise seed (and backups in M9).
    implementation(libs.kotlinx.serialization.json)

    // Optional exercise videos (spec: Media3 ExoPlayer). Only the player core; the UI is Compose.
    implementation(libs.androidx.media3.exoplayer)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
