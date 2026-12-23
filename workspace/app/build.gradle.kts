import java.util.Properties
import kr.bjj_oss.buildlogic.LocalBuildFields

plugins {
    alias(libs.plugins.jjs.android.application)
    alias(libs.plugins.jjs.android.compose.application)
    alias(libs.plugins.kotlin.serialization)
    // 플러그인은 debug/release 소스셋의 google-services.json을 자동 선택한다.
    alias(libs.plugins.gms)
}

android {
    namespace = "kr.bjj_oss"

    defaultConfig {
        applicationId = "kr.bjj_oss"
        versionCode = 4
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        create("upload") {
            val properties = Properties()
            rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { properties.load(it) }
            storeFile = rootProject.file("../oss-play-upload.jks")
            keyAlias = "oss-upload"
            storePassword = properties.getProperty("RELEASE_STORE_PASSWORD", "")
            keyPassword = properties.getProperty("RELEASE_KEY_PASSWORD", "")
        }
    }

    val localFields = LocalBuildFields(project)
    buildTypes {
        configureEach {
            with(localFields) {
                webOrigin()
                manifestPlaceholders["KAKAO_NATIVE_APP_KEY"] = stringField("KAKAO_NATIVE_APP_KEY")
                stringField("NOTICES_PATH")
                stringField("SERVICE_TERMS_PATH")
                stringField("COMMUNITY_GUIDELINES_PATH")
                stringField("PRIVACY_POLICY")
                stringField("MARKETING_POLICY")
                stringField("SETTINGS_SUPPORT_EMAIL", fallback = "jiujitsulab.team@gmail.com", allowGradleOverride = true)
                stringField("SETTINGS_STORE_URL", fallback = "https://play.google.com/store/apps/details?id=kr.bjj_oss", allowGradleOverride = true)
            }
        }

        getByName("release") {
            signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    implementation(libs.androidx.lifecycle.process)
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
