import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.han.envconfig"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.han.envconfig"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.2.0"
        // 只打包手机常用的两个 ABI，控制 APK 体积（Xray/WireGuard 原生库较大）
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // 固定签名密钥：云端每次构建生成的调试签名不同，会导致新版无法覆盖安装旧版；
    // 用仓库内这把个人签名密钥后，所有版本签名一致，可直接覆盖更新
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
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("han")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // WireGuard tunnel 库使用 Java 8 特性，官方要求开启 core library desugaring
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    // WireGuard 官方 Android 隧道库（GoBackend userspace 实现，含原生库）
    implementation("com.wireguard.android:tunnel:1.0.20260102")
    // Xray 核心（机场节点连接）：2dust/AndroidLibXrayLite v26.12.11 官方 AAR
    implementation(files("libs/libv2ray.aar"))
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}

// Xray 核心 AAR 体积 62MB，超过 GitHub 网页上传上限，不进仓库；构建时自动从官方 Release 下载
val libv2rayAar = layout.projectDirectory.file("libs/libv2ray.aar").asFile
val downloadLibv2ray by tasks.registering {
    onlyIf { !libv2rayAar.exists() }
    doLast {
        libv2rayAar.parentFile.mkdirs()
        val stream = URI("https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.11/libv2ray.aar").toURL().openStream()
        stream.use { input -> libv2rayAar.outputStream().use { output -> input.copyTo(output) } }
        println("libv2ray.aar downloaded: " + libv2rayAar.length() + " bytes")
    }
}
tasks.named("preBuild") { dependsOn(downloadLibv2ray) }
