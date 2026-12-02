plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "io.github.bob0098.nodepick"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.bob0098.nodepick" // 已定死，上架后不可改
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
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
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        // 设置页要显示版本号；AGP 8 起 BuildConfig 默认关闭，必须显式打开
        buildConfig = true
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    testOptions { unitTests.isReturnDefaultValues = true }
}

// Room 导出 schema，供迁移测试与结构审查使用；schema 目录入库
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // 数据与网络（许可证已核，均为 Apache-2.0）
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    // JSON（Apache-2.0，JetBrains 官方）：只需 JsonElement API，不引入 @Serializable 代码生成插件。
    // 用于解析节点池的 nodecheck.json —— 那是 17 万字符的嵌套结构，手写解析器不值得冒这个险。
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // 核心 AAR（放 app/libs，不入库；版本锁定见 docs/许可证审计表.md）
    implementation(files("libs/libv2ray.aar"))            // AndroidLibXrayLite v26.11.9 (LGPL-3.0)，含 Xray-core v26.11.9 (MPL-2.0)

    // hev-socks5-tunnel 2.20.0 (MIT) —— 默认不启用，原因见下：
    //   该 AAR 的 AndroidManifest 声明 minSdkVersion=29，与本项目 minSdk=24 冲突，
    //   processDebugMainManifest 会直接失败（已实测）。
    //   当前架构走 Xray 原生 TUN（startLoop(config, tunFd)），不需要 hev。
    //   若将来确需启用 hev，必须满足以下之一，并在 docs 登记：
    //     a) minSdk 提升到 29（会砍掉 Android 7.0-9 用户）
    //     b) tools:overrideLibrary="hev.socks5.tunnel" + 接受 API 24-28 运行时崩溃
    //     c) 拆成独立 flavor/模块，仅在 minSdk>=29 的变体引入
    // implementation(files("libs/hev-socks5-tunnel.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")

    // 单元测试：评分算法为纯 Kotlin，可在 JVM 上直接验证（不需要设备）
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
