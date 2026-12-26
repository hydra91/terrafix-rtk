plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "id.terrafix.rtk"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.terrafix.rtk"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "1.0.20"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val licenseSecret = (System.getenv("TERRAFIX_LICENSE_SECRET") ?: "DEV-LOCAL-ONLY").replace("\"", "\\\"")
        buildConfigField("String", "LICENSE_SECRET", "\"$licenseSecret\"")
    }

    signingConfigs {
        getByName("debug") {
            val envPath = System.getenv("TERRAFIX_KEYSTORE_PATH")
            storeFile = if (!envPath.isNullOrBlank()) file(envPath) else file("terrafix-debug.keystore")
            storePassword = System.getenv("TERRAFIX_KEYSTORE_PASS") ?: "terrafix2026"
            keyAlias = System.getenv("TERRAFIX_KEY_ALIAS") ?: "terrafix"
            keyPassword = System.getenv("TERRAFIX_KEY_PASS") ?: "terrafix2026"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
