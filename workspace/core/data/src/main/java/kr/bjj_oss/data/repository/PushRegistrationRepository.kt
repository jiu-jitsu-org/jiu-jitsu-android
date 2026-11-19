package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppResult

/** 실행·복귀·로그인·SDK 갱신에서 공통으로 사용하는 기기 등록 경계. */
interface PushRegistrationRepository {
    /** 폐기 대기를 먼저 처리하고, 표시 권한과 로그인 세션이 있을 때만 등록한다. */
    suspend fun synchronize(): AppResult<Unit>
}

/**
 * Firebase/OS 구현은 app에서 주입한다. data는 SDK에 의존하지 않고 토큰 수명만 조율한다.
 * 토큰은 식별자가 아닌 자격정보이므로 구현체는 값이나 예외 원문을 로그에 남기지 않는다.
 */
interface PushTokenClient {
    fun canDisplayNotifications(): Boolean
    suspend fun token(): String
    suspend fun deleteToken()
    fun clearNotifications()
}
