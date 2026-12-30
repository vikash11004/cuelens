plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "app.cuelens"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.cuelens"
        minSdk = 29
        targetSdk = 37
        versionCode = 12
        versionName = "0.6.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release credentials stay outside source control and Gradle command lines.
    val signingFile = providers.environmentVariable("CUELENS_KEYSTORE").orNull
    if (signingFile != null) {
        signingConfigs.create("distribution") {
            storeFile = rootProject.file(signingFile)
            storePassword = providers.environmentVariable("CUELENS_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("CUELENS_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("CUELENS_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (signingFile != null) signingConfig = signingConfigs.getByName("distribution")
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true }
}

room { schemaDirectory("$projectDir/schemas") }

configurations.matching { it.name in setOf("debugRuntimeClasspath", "releaseRuntimeClasspath") }
    .configureEach { resolutionStrategy.activateDependencyLocking() }

dependencies {
    implementation(project(":domain"))
    implementation(libs.media.transformer)
    implementation(libs.zxing.core)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material)
    implementation(libs.activity)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.video)
    implementation(libs.camera.view)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.vm)
    implementation(libs.navigation)
    implementation(libs.window)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.android.junit)
    androidTestImplementation(libs.android.runner)
    androidTestImplementation(libs.espresso)
    debugImplementation(libs.compose.manifest)
}
