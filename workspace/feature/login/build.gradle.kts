import kr.bjj_oss.buildlogic.LocalBuildFields

plugins {
    alias(libs.plugins.jjs.android.feature)
    alias(libs.plugins.compose.screenshot)
}

android {
    namespace = "kr.bjj_oss.login"

    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        buildConfig = true
    }

    val localFields = LocalBuildFields(project)
    buildTypes {
        configureEach {
            with(localFields) {
                // debug는 dev-api가 검증하는 DEV_GOOGLE_OAUTH_WEB_CLIENT_ID를 사용한다.
                // 개발 설정 누락 시 release 값으로 빌드하면 계정 선택까지 성공한 뒤 서버에서
                // aud 불일치로 거절될 수 있으므로, 빌드 시점에 환경별 설정을 확인한다.
                stringField("GOOGLE_OAUTH_WEB_CLIENT_ID", shared = false)
            }
        }

        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        screenshotTests {
            imageDifferenceThreshold = 0.0001f
        }
    }
}

dependencies {

    implementation(projects.core.data)
    implementation(projects.core.model)

    implementation(libs.androidx.material3)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // SNS Login
    implementation(libs.kakao.user)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.googleid)

    testImplementation(libs.junit)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.ui.tooling)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
