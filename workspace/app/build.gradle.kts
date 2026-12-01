import java.util.Properties

plugins {
    alias(libs.plugins.jjs.android.application)
    alias(libs.plugins.jjs.android.compose.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.secrets)
    // 플러그인은 debug/release 소스셋의 google-services.json을 자동 선택한다.
    alias(libs.plugins.gms)
}

val properties = Properties()
properties.load(project.rootProject.file("local.properties").inputStream())

// Public frontend origins; local/CI overrides never derive from backend API URLs.
fun webOriginField(key: String, fallback: String): String {
    val value = providers.gradleProperty(key).orNull ?: properties.getProperty(key) ?: fallback
    val origin = value.trim().removeSurrounding("\"").trimEnd('/')
    require(origin.none { it == '\n' || it == '\r' || it == '\\' || it == '"' })
    return "\"$origin\""
}

android {
    namespace = "kr.bjj_oss"

    defaultConfig {
        applicationId = "kr.bjj_oss"
        buildConfigField("String", "SETTINGS_SUPPORT_EMAIL", webOriginField("SETTINGS_SUPPORT_EMAIL", "jiujitsulab.team@gmail.com"))
        buildConfigField("String", "SETTINGS_STORE_URL", webOriginField("SETTINGS_STORE_URL", "https://play.google.com/store/apps/details?id=kr.bjj_oss"))
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
//            val kakaoKey = properties.getProperty("KAKAO_NATIVE_APP_KEY") ?: ""

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            buildConfigField ("boolean", "DEV", "false")
            buildConfigField("String", "OSS_BASE_URL", properties.getProperty("BASE_URL"))
            buildConfigField("String", "OSS_WEB_ORIGIN", webOriginField("WEB_ORIGIN", ""))
            buildConfigField("String", "COMMUNITY_NOTIFICATION_PATH", properties.getProperty("COMMUNITY_NOTIFICATION_PATH"))
            buildConfigField("String", "COMMUNITY_ME_PATH", properties.getProperty("COMMUNITY_ME_PATH"))
            buildConfigField("String", "COMPETITION_PATH", properties.getProperty("COMPETITION_PATH"))
        }

        getByName("debug") {

            buildConfigField("boolean", "DEV", "true")
            buildConfigField("String", "OSS_BASE_URL", properties.getProperty("DEV_BASE_URL"))
            buildConfigField("String", "OSS_WEB_ORIGIN", webOriginField("DEV_WEB_ORIGIN", ""))
            buildConfigField("String", "COMMUNITY_NOTIFICATION_PATH", properties.getProperty("COMMUNITY_NOTIFICATION_PATH"))
            buildConfigField("String", "COMMUNITY_ME_PATH", properties.getProperty("COMMUNITY_ME_PATH"))
            buildConfigField("String", "COMPETITION_PATH", properties.getProperty("COMPETITION_PATH"))
        }
    }
}

dependencies {

    implementation(projects.core.ui)
    implementation(projects.core.data)
    implementation(projects.core.model)
    // 푸시 목적지도 공통 WebView URL 정책을 재사용한다.
    implementation(projects.core.webview)
    implementation(projects.feature.login)
    implementation(projects.feature.nickname)
    implementation(projects.feature.profile)
    implementation(projects.feature.setting)
    implementation(projects.feature.competition)
    implementation(projects.feature.web)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    // Activity 창의 접힘 방향과 가림 영역을 관찰해 Belt Crowd에 전달한다.
    implementation(libs.androidx.window)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.navigation)
    implementation(libs.androidx.compose.material.iconsExtended)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.analytics)
    // 프로세스 종료 후에도 네트워크 복구 시 토큰 등록/폐기를 재시도한다.
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.kakao.user)

    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)

    androidTestImplementation(projects.core.webview)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
