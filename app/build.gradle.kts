import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/** Compose Multiplatform 版本：必须与 Miuix 编译时使用的版本一致 */
val composeVersion = "1.10.3"
val miuixVersion = "0.8.8"

android {
    namespace = "com.aeroheaven.neteasewear"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aeroheaven.neteasewear"
        // Android 8.0 / Wear OS 2 起
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "1.9.5"

        ndk {
            // 覆盖目前主流手表 SoC
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    // 固定签名。
    //
    // 默认的 debug 签名用的是 runner 上临时生成的 ~/.android/debug.keystore，
    // 每次 CI 构建的签名都不一样，装第二次会报 INSTALL_FAILED_UPDATE_INCOMPATIBLE。
    // 这里把密钥随仓库固定下来，保证所有产物签名一致、可以覆盖升级。
    // 公开仓库 + 个人自用分发，密钥是公开的，不用于任何商店。
    signingConfigs {
        create("fixed") {
            // 优先用环境变量（CI 从 GitHub Secrets 解码出的临时 keystore），
            // 没配就回退到仓库内的 keystore，本地构建照常。
            val envKeystore = System.getenv("NCM_KEYSTORE")?.takeIf { it.isNotBlank() }
            storeFile = if (envKeystore != null) {
                file(envKeystore)
            } else {
                rootProject.file("keystore/ncm-wear.jks")
            }
            storePassword = System.getenv("NCM_STORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "ncmwear2026"
            keyAlias = System.getenv("NCM_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "ncmwear"
            keyPassword = System.getenv("NCM_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "ncmwear2026"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            signingConfig = signingConfigs.getByName("fixed")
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("org.jetbrains.compose.runtime:runtime:$composeVersion")
    implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
    implementation("org.jetbrains.compose.ui:ui:$composeVersion")
    implementation("org.jetbrains.compose.ui:ui-graphics:$composeVersion")

    // Xiaomi HyperOS 设计语言
    implementation("top.yukonga.miuix.kmp:miuix:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-icons:$miuixVersion")

    // 扫码登录：生成二维码矩阵
    implementation("com.google.zxing:core:3.5.3")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // 播放：Media3 + MediaSession（Wear 媒体控制）
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    // 播放直链需要自定义 UA / Referer / Cookie，显式依赖 datasource 免得靠传递依赖
    implementation("androidx.media3:media3-datasource:1.6.1")
    implementation("androidx.media3:media3-session:1.6.1")
}
