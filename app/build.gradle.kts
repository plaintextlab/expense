plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.simpleexpense"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.simpleexpense"
        minSdk = 26
        targetSdk = 35
        // CI builds number themselves by run, so each APK installs as an update.
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "0.1.$run"
    }

    signingConfigs {
        // A committed key with the standard public "android" passwords (not a secret). Debug and
        // release are signed with it, so every build installs over the previous one, keeping data.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        // The APK people install. R8 shrinking and optimisation make Compose several times
        // faster than a debug build, which matters most on low-end and keypad phones.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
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
    }
    sourceSets {
        // Exported Room schemas, used by MigrationTestHelper in future migration tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    // Every schema version is exported and committed so migrations can be written and tested.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)

    // Daily auto-backup: WorkManager runs it reliably once a day across reboots and Doze;
    // DocumentFile writes into the folder the user picked (Storage Access Framework).
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.documentfile)
    // Installs the libraries' precompiled startup profiles, so screens are fast from first launch.
    implementation(libs.androidx.profileinstaller)
    ksp(libs.androidx.room.compiler)
    androidTestImplementation(libs.androidx.room.testing)

    testImplementation(libs.junit)
    // Tests only, never in the APK: runs the Room migrations on real SQLite on the JVM.
    testImplementation(libs.sqlite.jdbc)
}
