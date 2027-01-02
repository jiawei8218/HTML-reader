import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    // 界面截图（Paparazzi 离屏渲染）
    id("app.cash.paparazzi")
}

android {
    namespace = "com.example.htmlreader"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.htmlreader"
        minSdk = 30
        targetSdk = 35
        versionCode = 14
        versionName = "1.4"
    }

    // 签名优先级：
    // 1) 项目根目录或 app/ 下的 keystore.properties（正式发布密钥，不入库）
    // 2) app/reader.jks（本地固定开发签名，密码 readerdev）
    // 3) 回落到默认 debug 签名
    val keystorePropsFile = listOf(
        rootProject.file("keystore.properties"),
        file("keystore.properties"),
    ).firstOrNull { it.exists() }
    val localKeyStore = file("reader.jks")
    signingConfigs {
        if (keystorePropsFile != null) {
            val props = Properties().apply {
                keystorePropsFile.inputStream().use { load(it) }
            }
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        } else if (localKeyStore.exists()) {
            create("shared") {
                storeFile = localKeyStore
                storePassword = "readerdev"
                keyAlias = "reader"
                keyPassword = "readerdev"
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        debug {
            signingConfigs.findByName("shared")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
                ?: signingConfigs.findByName("shared")?.let { signingConfig = it }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // 本地文件 → WebView 同源服务
    implementation("androidx.webkit:webkit:1.12.1")
    // SAF 目录遍历
    implementation("androidx.documentfile:documentfile:1.0.1")

    // 阅读进度 + 标注
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
