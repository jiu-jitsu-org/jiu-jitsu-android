plugins {
    alias(libs.plugins.jjs.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "kr.bjj_oss.competition" }

dependencies {
    // 목적지 serializer는 목적지를 선언한 모듈에서 생성해야 런타임 등록 시 실패하지 않는다.
    implementation(libs.kotlinx.serialization)
}
