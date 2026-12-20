plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.han.aireply"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.han.aireply"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"
    }

    // 固定签名：保证后续版本可以覆盖安装。此密钥为本应用专用，公开仓库会暴露签名材料，
    // 仅适合个人分发；正式上架前应迁移到仓库 Secrets 并更换发布签名。
    signingConfigs {
        create("han") {
            storeFile = file("keystore/han-aireply-signing.p12")
            storePassword = "xiaohan-aireply-2026"
            keyAlias = "xiaohan-aireply"
            keyPassword = "xiaohan-aireply-2026"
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
}
