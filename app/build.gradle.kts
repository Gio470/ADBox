import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// The release key stays outside this project: adbox-release.jks and a properties file with its password. Without them the APK is left unsigned.
val releaseKey = File(System.getProperty("user.home"), ".android/adbox-release.jks")
val releaseKeyPassword = File(System.getProperty("user.home"), ".android/adbox-release.properties").takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("password") }

android {
    namespace = "dev.adbox.toolkit"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.1.0"
    defaultConfig {
        applicationId = "dev.adbox.toolkit"
        minSdk = 31
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
    }
    signingConfigs {
        if (releaseKey.isFile && releaseKeyPassword != null) create("release") {
            storeFile = releaseKey
            storePassword = releaseKeyPassword
            keyAlias = "adbox"
            keyPassword = releaseKeyPassword
            enableV3Signing = true
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("release")
            // Leaves out library code and resources ADBox doesn't use.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

// Only needed to read crash reports with shortened names, and proguard-rules.pro keeps the names.
composeCompiler { includeComposeMappingFile = false }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.icons)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.navigationevent)
    implementation(libs.splashscreen)
    implementation(libs.coroutines)
    // The component set that gives FinaSU its look.
    implementation(libs.coui.material3)
    implementation(libs.coui.icons)
    implementation(libs.material.kolor)
    implementation(libs.liquid)
    // Unpacks the xz data inside payload.bin.
    implementation(libs.xz)
}
