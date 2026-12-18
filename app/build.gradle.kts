plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val tpVersionCode = providers.gradleProperty("TP_VERSION_CODE").getOrElse("1").toInt()
val tpVersionName = providers.gradleProperty("TP_VERSION_NAME").getOrElse("0.1.0")

android {
    namespace = "com.tiebapura.app"
    // miuix 0.9.5-rc03 依赖 Compose 1.13.0-rc01，其 AAR 元数据要求 compileSdk ≥ 37.1
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.tiebapura.app"
        minSdk = 26
        targetSdk = 37
        versionCode = tpVersionCode
        versionName = tpVersionName
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.window)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    // 登录 Cookie 加密落盘（隐私政策承诺）
    implementation(libs.androidx.security.crypto)

    // 材质 R1：backdrop（图层录制 + 模糊采样）+ 连续曲率形状
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)

    debugImplementation(libs.compose.ui.tooling)
}
