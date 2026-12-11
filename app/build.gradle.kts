plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ar.martin.mittslive"
    compileSdk = 34

    defaultConfig {
        applicationId = "ar.martin.mittslive"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("mitts") {
            storeFile = file("mitts.jks")
            storePassword = "mitts1234"
            keyAlias = "mitts"
            keyPassword = "mitts1234"
        }
    }

    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("mitts") }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("mitts")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
