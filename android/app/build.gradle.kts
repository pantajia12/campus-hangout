import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    // 타입 안전한 네비게이션 라우트(@Serializable)에 필요
    alias(libs.plugins.kotlin.serialization)
}

// Push notifications need the Firebase project file (not committed: each developer downloads it from the
// Firebase console into android/app/). Without it the app builds and runs the same, just without pushes.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
} else {
    logger.lifecycle("google-services.json not found in android/app: building without push notifications.")
}

// Server address used when the app starts for the first time (it can be changed inside the app).
// Default: the PC that runs the emulator. Override in android/local.properties, e.g.
//   campus.apiBaseUrl=http://192.168.0.12:8080/
// or for one build (the cloud demo APK): ./gradlew assembleDebug -Pcampus.apiBaseUrl=https://example.com/
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val apiBaseUrl: String = (
    (findProperty("campus.apiBaseUrl") as String?)
        ?: localProperties.getProperty("campus.apiBaseUrl")
        ?: "http://10.0.2.2:8080/"
    )
    .trim()
    .let { if (it.endsWith("/")) it else "$it/" }

android {
    namespace = "com.campushangout.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.campushangout.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        // Plain http is only allowed in debug builds (local servers); release builds need https.
        manifestPlaceholders["usesCleartextTraffic"] = "false"
    }

    buildTypes {
        debug {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    // Network and local storage
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.androidx.datastore.preferences)

    // Push notifications (always compiled in; only active when google-services.json was present at build time)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
