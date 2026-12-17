import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Releases pass their tag, e.g. "v0.1.0".
val appVersion = providers.environmentVariable("VERSION").orNull
    ?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "0.5.0"

// The latest entry of the changelog, shown under "What's new". Base64 keeps it a plain string.
val changes = rootProject.file("CHANGELOG.md").readText().split("\n## ").getOrElse(1) { "" }
    .substringAfter('\n').substringBefore("\n[").trim()
val encodedChanges: String = Base64.getEncoder().encodeToString(changes.toByteArray())

val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "com.sachinth19.cadence"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sachinth19.cadence"
        minSdk = 26
        targetSdk = 35
        versionName = appVersion
        versionCode = appVersion.substringBefore('-').split(".")
            .map { it.toIntOrNull() ?: 0 }
            .let { it.getOrElse(0) { 0 } * 10000 + it.getOrElse(1) { 0 } * 100 + it.getOrElse(2) { 0 } }
            .coerceAtLeast(1)
        buildConfigField("String", "CHANGES", "\"$encodedChanges\"")
    }

    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storeType = "pkcs12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "cadence"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // Media3's player APIs are marked unstable; the version is pinned.
        disable += "UnsafeOptInUsageError"
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        optIn.addAll(
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource)
    implementation(libs.media3.extractor)
    implementation(libs.media3.session)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
