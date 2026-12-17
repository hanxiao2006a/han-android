plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.han.englishwords"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.han.englishwords"
        minSdk = 24
        targetSdk = 35
        versionCode = 44
        versionName = "2.37"
    }

    signingConfigs {
        create("han") {
            storeFile = file("keystore/han-signing.p12")
            storePassword = "jindouyun2026"
            keyAlias = "jindouyun"
            keyPassword = "jindouyun2026"
            storeType = "PKCS12"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("han")
        }
        release {
            signingConfig = signingConfigs.getByName("han")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.2")
    // NotificationCompat/FileProvider/WindowCompat 等 core 类的显式依赖（与 activity 1.9.2 传递版本一致）
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    // AnimatedVisibility etc. for the textbook folder tree (v2.20)
    implementation("androidx.compose.animation:animation")
    // ML Kit on-device OCR for 拍照翻译 (bundled Chinese + Latin models, offline)
    implementation("com.google.mlkit:text-recognition:16.0.0")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.0")
}
