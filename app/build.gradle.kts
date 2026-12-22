plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.basoncao.plantai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.basoncao.plantai"
        minSdk = 26
        targetSdk = 35
        // versionCode MUST increase monotonically with every published
        // build (never reuse or lower it), otherwise Android refuses to
        // install the update over the existing app. Bump both together:
        // alpha03 -> versionCode 3, alpha04 -> 4, ... 1.0.0 -> 100.
        versionCode = 13
        versionName = "1.0.0-alpha13"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Default Pl@ntNet proxy (Cloudflare Worker). Empty until deployed;
        // can be overridden per-device in Settings.
        buildConfigField(
            "String", "PLANTNET_PROXY_URL",
            "\"${project.findProperty("plantnetProxyUrl") ?: ""}\""
        )
    }
    // Fixed signing key: debug and release are signed with the SAME key
    // whenever the environment provides it, so every new build installs
    // directly over the previous one (same applicationId, same signature,
    // higher versionCode) without uninstalling. The keystore and passwords
    // live outside the repo: CI decodes the ANDROID_KEYSTORE_BASE64 secret
    // to a temp file and exports the four RELEASE_* variables below.
    // Without them (local dev machine) debug falls back to the default
    // debug key and release stays unsigned; an unsigned or differently
    // signed APK must never be published as an update.
    val releaseStoreFile = System.getenv("RELEASE_STORE_FILE")
    val releaseStorePassword = System.getenv("RELEASE_STORE_PASSWORD")
    val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
    val releaseKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    val hasFixedSigning = !releaseStoreFile.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()
    if (!hasFixedSigning) {
        logger.warn(
            "PlantAI: RELEASE_STORE_FILE/RELEASE_STORE_PASSWORD/" +
                "RELEASE_KEY_ALIAS/RELEASE_KEY_PASSWORD not set; debug uses " +
                "the default debug key and release will be UNSIGNED."
        )
    }
    signingConfigs {
        if (hasFixedSigning) {
            create("fixed") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                // PKCS12 keystore; keep v1+v2 signatures for old devices.
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }
    buildTypes {
        debug {
            // No applicationIdSuffix: debug must share the release package
            // name so builds install over each other.
            signingConfigs.findByName("fixed")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("fixed")?.let { signingConfig = it }
        }
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = false
        warningsAsErrors = false
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work)
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.coroutines)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.litert)
    implementation(libs.androidx.exifinterface)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
