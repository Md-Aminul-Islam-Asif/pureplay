import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun config(name: String, default: String = "") =
    providers.environmentVariable(name).orNull ?: local.getProperty(name, default)
fun literal(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.pureplay.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.pureplay.app"
        minSdk = 26
        targetSdk = 36
        versionCode = config("PUREPLAY_CODE", "10500").toInt()
        versionName = config("PUREPLAY_VERSION", "1.5.0")
        buildConfigField("String", "UPDATE_URL", literal(config("PUREPLAY_UPDATE_URL")))
        buildConfigField("String", "YOUTUBE_KEY", literal(config("YOUTUBE_API_KEY")))
    }
    signingConfigs {
        if (config("SIGNING_FILE").isNotEmpty()) create("family") {
            storeFile = rootProject.file(config("SIGNING_FILE"))
            storePassword = config("SIGNING_PASSWORD")
            keyAlias = config("SIGNING_ALIAS", "pureplay")
            keyPassword = config("SIGNING_KEY_PASSWORD", config("SIGNING_PASSWORD"))
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("family") }
    }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = true
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(project(":core:auth"))
    implementation(project(":core:engine"))
    implementation(project(":core:player"))
    implementation(project(":core:updater"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
}

