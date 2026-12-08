plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// La llave de firma vive en los secretos del repo (UMBRAL_KEYSTORE, UMBRAL_KS_PASS).
// Sin ella (p. ej. compilando en tu PC) se firma con la llave de depuración.
val llave = file("umbral.jks")
val clave: String? = System.getenv("UMBRAL_KS_PASS")
val firmaPropia = llave.exists() && !clave.isNullOrEmpty()

android {
    namespace = "io.github.airktcher27.umbral"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.airktcher27.umbral"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "0.2.2"
    }

    signingConfigs {
        create("umbral") {
            if (firmaPropia) {
                storeFile = llave
                storePassword = clave
                keyAlias = "umbral"
                keyPassword = clave
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (firmaPropia) signingConfigs.getByName("umbral") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.ui.text.ExperimentalTextApi",
        )
    }
    buildFeatures { compose = true }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
}
