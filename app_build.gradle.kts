plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Production signing is opt-in. The compact test APK keeps its existing debug signer.
val releaseSigningNames = listOf("NOVA_RELEASE_STORE_FILE", "NOVA_RELEASE_STORE_PASSWORD",
    "NOVA_RELEASE_KEY_ALIAS", "NOVA_RELEASE_KEY_PASSWORD")
val releaseSigningValues = releaseSigningNames.associateWith { providers.environmentVariable(it).orNull }
val releaseSigningRequested = releaseSigningValues.values.any { it != null }
if (releaseSigningRequested) {
    require(releaseSigningValues.values.all { !it.isNullOrBlank() }) {
        "Incomplete NOVA release signing configuration; supply all four environment variables."
    }
    require(file(requireNotNull(releaseSigningValues["NOVA_RELEASE_STORE_FILE"])).isFile) {
        "NOVA release signing keystore file is unavailable."
    }
}

android {
    namespace = "com.example.novaaiagent"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.novaaiagent"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "0.8.0-Pro"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (releaseSigningRequested) {
            create("novaRelease") {
                storeFile = file(requireNotNull(releaseSigningValues["NOVA_RELEASE_STORE_FILE"]))
                storePassword = releaseSigningValues["NOVA_RELEASE_STORE_PASSWORD"]
                keyAlias = releaseSigningValues["NOVA_RELEASE_KEY_ALIAS"]
                keyPassword = releaseSigningValues["NOVA_RELEASE_KEY_PASSWORD"]
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningRequested) signingConfig = signingConfigs.getByName("novaRelease")
            ndk { abiFilters.add("arm64-v8a") }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Standard installable ARM64 build; keep the validated app ID and debug signing for continuity.
        // Production release remains separately signed with its existing application ID.
        create("compact") {
            initWith(getByName("release"))
            applicationIdSuffix = ".compact.translator"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            ndk { abiFilters.add("arm64-v8a") }
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.browser:browser:1.8.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Stage 3: Room Database (KSP 2.2.21-2.0.4 + Room 2.7.2)
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")

    // Stage 3: Preferences DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.2")

    // Stage 3: OkHttp for Gemini REST API
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Stage 5: WorkManager for resilient background tasks
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // v0.8.0-Pro: On-device offline inference (arm64-v8a; graceful fallback otherwise)
    implementation("com.google.mediapipe:tasks-genai:0.10.22")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.10.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    testImplementation("junit:junit:4.13.2")
    // JVM-only real SQLite engine for executing and verifying production migration SQL.
    testImplementation("org.xerial:sqlite-jdbc:3.50.3.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // Use a real JSON implementation in local JVM tests instead of Android's mocked org.json stubs.
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
