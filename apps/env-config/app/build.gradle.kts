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
        versionCode = 3
        versionName = "1.1.1"
        // 只打包手机常用的两个 ABI，控制 APK 体积（Xray/WireGuard 原生库较大）
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
