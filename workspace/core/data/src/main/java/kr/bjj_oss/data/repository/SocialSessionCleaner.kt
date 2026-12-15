package kr.bjj_oss.data.repository

/**
 * 앱 세션 종료를 소셜 로그인 제공자에게 알린다.
 *
 * 세션 저장소가 호출 시점을 결정하고, SDK를 사용하는 로그인 모듈이 제공자별 정리를 수행한다.
 * 구현체는 개별 SDK 오류를 처리해 이미 끝난 앱 세션의 로그아웃을 실패로 보고하지 않도록 한다.
 */
fun interface SocialSessionCleaner {
    suspend fun clear()
}
