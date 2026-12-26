import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.vibecoding.reader"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vibecoding.reader"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "2026.12.27.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // debug 默认关闭自动检查；release 在对应 buildType 里打开。不向包内写入任何令牌。
        buildConfigField("boolean", "UPDATE_CHECKS_ENABLED", "false")
        buildConfigField("String", "UPDATE_GITHUB_OWNER", "\"Acidmoon\"")
        buildConfigField("String", "UPDATE_GITHUB_REPO", "\"DeepRead\"")
        buildConfigField("String", "UPDATE_CDN_BASE_URL", "\"https://fitness.acidmoon.online/deepread\"")
        buildConfigField("String", "LIBRARY_BASE_URL", "\"https://library.waterhill.cyou\"")
    }

    signingConfigs {
        // 若根目录或本模块存在 gitignored 的 key.properties，则配置正式 release 签名。
        // 未提供密钥时不创建该配置，也不生成/替换任何密钥。
        val keyPropsFile = listOf(
            rootProject.file("key.properties"),
            file("key.properties")
        ).firstOrNull { it.exists() }
        if (keyPropsFile != null) {
            val props = Properties()
            FileInputStream(keyPropsFile).use { props.load(it) }
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            // 没有正式密钥时继续用 debug 签名，便于本机安装；这不是正式发布签名。
            // 正式更新资产绝不能使用这种 fallback 包，见 docs/github-release-updates.md。
            signingConfig = if (signingConfigs.findByName("release") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            buildConfigField("boolean", "UPDATE_CHECKS_ENABLED", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // PDF outline / metadata only; rendering uses Android PdfRenderer
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.xerial:sqlite-jdbc:3.45.3.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
