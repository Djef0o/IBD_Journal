import java.util.Properties

val keystorePropertiesFile = rootProject.file("keystore.properties")
val hasReleaseKeystore = keystorePropertiesFile.exists()
val keystoreProperties = Properties().apply {
    if (hasReleaseKeystore) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "fr.ibdjournal.app"
    compileSdk = 37

    // F-Droid rejects the dependency metadata block signed by Google.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "fr.ibdjournal.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 21
        versionName = "1.19"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Installs beside the release app so testing never touches its data.
            applicationIdSuffix = ".debug"
        }
        release {
            // R8: removes unused code (mainly material-icons-extended) and optimizes.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
            vcsInfo.include = false
        }
    }

    buildFeatures {
        compose = true
    }

    // Declares the app's languages to the system (per-app language choice, Android 13+),
    // from the values-xx folders present. Default resource language: res/resources.properties.
    androidResources {
        generateLocaleConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Regression tests drive the real UI: no animation, or the test races them.
    testOptions {
        animationsDisabled = true
    }
}

dependencies {
    // Core / Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.appcompat)

    // Compose (versions managed by the BOM)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.navigation.compose)

    // Multiplatform core: models, Room database (entities, DAOs), computations; exposes Room and kotlinx-datetime.
    implementation(project(":shared"))

    // Persistence
    implementation(libs.androidx.datastore.preferences)

    // Network: OpenFoodFacts API
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)

    // Camera + barcode scanning (ZXing)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    // Lab report import: PDF text read on the device, no OCR and nothing sent out.
    implementation(libs.pdfbox.android)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Local encryption: database (SQLCipher), PIN and biometric unlock, auto-lock.
    // SQLCipher: the AAR built from source (see fdroid/build-sqlcipher.sh) when present,
    // otherwise the Maven Central artifact.
    val sourceBuiltSqlcipher = file("libs/sqlcipher-android.aar")
    if (sourceBuiltSqlcipher.exists()) {
        implementation(files(sourceBuiltSqlcipher))
    } else {
        implementation(libs.sqlcipher.android)
    }
    implementation(libs.androidx.biometric)
    implementation(libs.zip4j)
    implementation(libs.androidx.lifecycle.process)

    // Regression tests: drive the real UI on a device or emulator (see .github/workflows/ci.yml).
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // Pinned: the version Compose pulls crashes on API 37 (InputManager.getInstance).
    androidTestImplementation(libs.androidx.test.espresso.core)
    // Adds the Compose test activity to the debug manifest only.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
