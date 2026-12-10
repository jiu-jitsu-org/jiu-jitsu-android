package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.LoginInfo
import kr.bjj_oss.model.UserProfileInfo

/** Account operations exposed as app models, never Retrofit response types. */
interface UserRepository {
    /** 자동 로그인 후 표시 정보를 보강한다. 조회 실패 시 기존 캐시를 유지한다. */
    suspend fun refreshCachedProfile()
    suspend fun getUserProfileInfo(): AppResult<UserProfileInfo>

    suspend fun updateUserProfileInfo(
        nickname: String,
        profileImageUrl: String,
    ): AppResult<UserProfileInfo>

    suspend fun updateNickname(nickname: String): AppResult<UserProfileInfo>

    suspend fun signupUser(
        nickname: String,
        isMarketingAgreed: Boolean,
    ): AppResult<LoginInfo>

    suspend fun checkSignupNickname(nickname: String): AppResult<Boolean>

    suspend fun checkNickname(
        nickname: String,
    ): AppResult<Boolean>

    // 기기 등록은 PushRegistrationRepository에서 세션/권한/폐기 대기와 함께 조율한다.
}
