import kr.bjj_oss.buildlogic.LocalBuildFields

plugins {
    alias(libs.plugins.jjs.android.library)
    alias(libs.plugins.jjs.hilt)
}

android {
    namespace = "kr.bjj_oss.data"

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
                webOrigin()
                stringField("BASE_URL", "OSS_BASE_URL", shared = false)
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
}

dependencies {

    api(projects.core.model)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlin.serialization)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.moshi.kotlin)
    implementation(libs.okhttp.logging)
    implementation(libs.okhttp.profiler)
    implementation(libs.androidx.datastore)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
