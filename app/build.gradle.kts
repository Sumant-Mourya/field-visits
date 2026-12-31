import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// The Play Store upload key. keystore.properties and the key file stay out of git (.gitignore).
// Without them the release build is signed with the standard debug key, like the APK on the
// GitHub release, so anyone can still build it.
val uploadKey: Properties? = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

// Which Firebase project the app talks to. firebase.properties stays out of git; without it the app
// uses the Firebase emulators on this computer (see firebase/README.md). Naming the emulators' host
// chooses them too, so the tests never run against the real project.
val firebaseEmulatorHost: String? = providers.gradleProperty("firebaseEmulatorHost").orNull
val firebaseProject: Properties? = rootProject.file("firebase.properties")
    .takeIf { it.exists() && firebaseEmulatorHost == null }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

android {
    namespace = "com.ganakya.fieldvisits"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ganakya.fieldvisits"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "2.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val useEmulators = firebaseProject == null
        buildConfigField("boolean", "FIREBASE_EMULATORS", useEmulators.toString())
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${firebaseProject?.getProperty("projectId") ?: "demo-field-visits"}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${firebaseProject?.getProperty("appId") ?: "1:1:android:1"}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${firebaseProject?.getProperty("apiKey") ?: "emulator"}\"")
        // 10.0.2.2 is this computer, seen from an Android emulator. For a phone on a cable, run
        // `adb reverse tcp:8180 tcp:8180` and the same for 9199, and pass -PfirebaseEmulatorHost=127.0.0.1
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"${firebaseEmulatorHost ?: "10.0.2.2"}\"")
        // The emulators speak plain HTTP; the real servers never do.
        manifestPlaceholders["usesCleartextTraffic"] = useEmulators.toString()
    }

    signingConfigs {
        if (uploadKey != null) {
            create("upload") {
                storeFile = rootProject.file(uploadKey.getProperty("storeFile"))
                storePassword = uploadKey.getProperty("storePassword")
                keyAlias = uploadKey.getProperty("keyAlias")
                keyPassword = uploadKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 removes the code and resources the app never uses (most of the Compose icon set,
            // for one), so the APK people download is a few MB instead of about 20.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (uploadKey != null) "upload" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true // the version name shown in Settings
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        // Lets ScreensTest take pictures of the screens as a phone would draw them.
        unitTests.all {
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.systemProperty("robolectric.logging", "stdout") // Android's log, in the test report
        }
    }

    // The database tests run both on the computer and on a device.
    sourceSets["test"].kotlin.srcDir("src/sharedTest/java")
    sourceSets["androidTest"].kotlin.srcDir("src/sharedTest/java")
    // MigrationTest reads the exported schemas to build a version 1 database and upgrade it.
    sourceSets["debug"].assets.srcDir("$projectDir/schemas")
}

ksp {
    // Keeps a copy of each database schema version in git, for writing migrations later.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.play.app.update)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // The database, photo, server and screen tests run on the computer, on Robolectric's Android.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
}
