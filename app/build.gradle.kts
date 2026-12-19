import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val tpVersionCode = providers.gradleProperty("TP_VERSION_CODE").getOrElse("1").toInt()
val tpVersionName = providers.gradleProperty("TP_VERSION_NAME").getOrElse("0.1.0")

/** release 签名参数（= 产出 unsigned APK 的兜底） */
data class TpReleaseSigning(
    val storeFile: java.io.File,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

/**
 * release 签名配置：优先读本机 keystore.properties（不入库），否则读 CI 环境变量
 * （TP_KEYSTORE_FILE / TP_KEYSTORE_PASSWORD / TP_KEY_ALIAS / TP_KEY_PASSWORD）。
 * 两者都没有返回 null → 产出 unsigned APK（本地未配签名的默认行为不变）。
 */
fun tpReleaseSigning(): TpReleaseSigning? {
    val ksFile = file("${rootDir}/keystore.properties").takeIf { it.exists() }
    if (ksFile != null) {
        val p = Properties()
        ksFile.inputStream().use { p.load(it) }
        val path = file(p.getProperty("storeFile"))
        if (path.exists()) {
            return TpReleaseSigning(
                storeFile = path,
                storePassword = p.getProperty("storePassword").orEmpty(),
                keyAlias = p.getProperty("keyAlias").orEmpty(),
                keyPassword = p.getProperty("keyPassword").orEmpty(),
            )
        }
    }
    val cf = System.getenv("TP_KEYSTORE_FILE")?.takeIf { it.isNotBlank() } ?: return null
    val f = file(cf)
    if (!f.exists()) return null
    return TpReleaseSigning(
        storeFile = f,
        storePassword = System.getenv("TP_KEYSTORE_PASSWORD").orEmpty(),
        keyAlias = System.getenv("TP_KEY_ALIAS").orEmpty(),
        keyPassword = System.getenv("TP_KEY_PASSWORD").orEmpty(),
    )
}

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

    // 正式版签名：本地可配 keystore.properties；CI 用 TP_* 环境变量（secrets）注入；
    // 都没有时不签名（产出 unsigned APK，不阻塞本地构建）
    val releaseSigning = tpReleaseSigning()
    if (releaseSigning != null) {
        signingConfigs {
            create("release") {
                storeFile = releaseSigning.storeFile
                storePassword = releaseSigning.storePassword
                keyAlias = releaseSigning.keyAlias
                keyPassword = releaseSigning.keyPassword
            }
        }
        buildTypes {
            named("release") {
                signingConfig = signingConfigs.getByName("release")
            }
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
