plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/* 晓寒词典 Wear OS 手表伴侣模块（v2.38 骨架）。
   与手机 App 同 applicationId，Wear OS 通过同包名配对安装。
   数据：内置样本子集 assets/watch_words.json（取自手机 words.json 前 60 词）；
   与手机同步走 Wear Data Layer（见 WearDataSync.kt，当前为骨架，待手机端接入后启用）。 */
android {
    namespace = "com.han.englishwords.wear"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.han.englishwords"
        minSdk = 30
        targetSdk = 34
        versionCode = 42
        versionName = "2.40"
    }

    signingConfigs {
        create("han") {
            storeFile = file("../app/keystore/han-signing.p12")
            storePassword = "jindouyun2026"
            keyAlias = "jindouyun"
            keyPassword = "jindouyun2026"
            storeType = "PKCS12"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("han") }
        release {
            signingConfig = signingConfigs.getByName("han")
            isMinifyEnabled = false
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
    implementation("androidx.wear.compose:compose-material3:1.5.6")
    implementation("androidx.wear.compose:compose-foundation:1.5.6")
    // Wear Data Layer：与手机同步词表/进度（骨架已接依赖，同步逻辑见 WearDataSync.kt）
    implementation("com.google.android.gms:play-services-wearable:18.1.0")
}
