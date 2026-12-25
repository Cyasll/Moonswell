plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val signingEnvironment = listOf("STORE_FILE", "STORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD").associateWith {
    providers.environmentVariable("MOONSWELL_SIGNING_$it").orNull
}
val hasReleaseKey = signingEnvironment.values.any { !it.isNullOrBlank() }
require(!hasReleaseKey || signingEnvironment.values.all { !it.isNullOrBlank() }) {
    "Provide the complete Moonswell signing configuration."
}

android {
    signingConfigs {
        if (hasReleaseKey) create("distribution") {
            storeFile = file(signingEnvironment.getValue("STORE_FILE")!!)
            storePassword = signingEnvironment.getValue("STORE_PASSWORD")
            keyAlias = signingEnvironment.getValue("KEY_ALIAS")
            keyPassword = signingEnvironment.getValue("KEY_PASSWORD")
        }
    }
    namespace = "com.moonswell.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.moonswell.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 21
        versionName = "1.0.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // An in-app language switch always needs all four locales, including when installed from a bundle.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "COMPUTER_PREVIEW", "true")
        }
        release {
            // Mac pairing remains a developer preview until the native adapter passes its gates.
            buildConfigField("boolean", "COMPUTER_PREVIEW", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("distribution")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Optional device QA fixtures are generated under build/ and never added to an app APK.
    sourceSets.getByName("androidTest").assets.srcDir(layout.buildDirectory.dir("generated/updateTestAssets"))

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    // The manifest merges this provider to configure which startup initializers may run.
    implementation("androidx.startup:startup-runtime:1.1.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.window:window:1.5.0")

    // Jetpack Compose + Latest Material 3 (1.4.0 via BOM)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.9.7")

    // Chrome Custom Tabs (seamless Google Login reuse!)
    implementation("androidx.browser:browser:1.9.0")

    // Theme & Config Persistence
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Bridge WebSocket & JSON-RPC 2.0
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Tooling & Tests
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
