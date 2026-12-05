plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "app.wikitoons"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.wikitoons"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.1.0-alpha.10"
        buildConfigField(
            "String",
            "PARSERS_BUNDLE_URL",
            "\"https://github.com/Kotatsu-Redo/kotatsu-parsers-redo/releases/download/parsers-bundle\"",
        )
        buildConfigField(
            "String",
            "PARSERS_BUNDLE_KEY",
            "\"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEA4WroqfxGfT+ObvS1ZrFVeTv3fV5kpS6j2CofE+USn0HsGaHAe0t70RdjBlNhOEDCyF8c/49w4S2IXQYpU5paA==\"",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.add("-opt-in=org.koitharu.kotatsu.parsers.DirectParsersAccess")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("com.squareup.okio:okio:3.17.0")
    implementation("com.github.clquwu:kotatsu-parsers-redo:3432a85ac0") {
        exclude(group = "org.json", module = "json")
    }
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("io.coil-kt.coil3:coil-compose:3.4.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.4.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
