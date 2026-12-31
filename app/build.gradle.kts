plugins {
    id("com.android.application") version "8.8.0"
    id("org.jetbrains.kotlin.android") version "2.0.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.0"
}

android {
    namespace = "org.echopath.spatial"
    compileSdk = 35
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "org.echopath.spatial"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters.add("arm64-v8a") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("com.pico.spatial:bom:6.3.4"))
    implementation("com.pico.spatial.foundation:foundation")
    implementation("com.pico.spatial.core:core")
    implementation("com.pico.spatial.tracking:tracking")
    implementation("com.pico.spatial.sense:sense")
    implementation("com.pico.spatial.ui:foundation")
    implementation("com.pico.spatial.ui:platform")
    implementation("com.pico.spatial.ui:design")
}

configurations.all {
    exclude(group = "androidx.compose.ui", module = "ui")
    exclude(group = "androidx.compose.ui", module = "ui-graphics")
    exclude(group = "androidx.compose.ui", module = "ui-text")
    exclude(group = "androidx.compose.foundation", module = "foundation")
}

