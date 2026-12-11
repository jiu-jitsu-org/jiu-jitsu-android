package kr.bjj_oss.data.repository

import kr.bjj_oss.model.SessionUpdate
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Owns the authenticated session shared by startup, login, and profile features.
 *
 * Features interact with this contract instead of DataStore keys or networking globals. That
 * keeps encrypted persistence and request-header synchronization inside `core:data`.
 */
interface SessionRepository {
    /** True after explicit logout or withdrawal until a new session starts. */
    val explicitlySignedOut: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    val isClearingSession: kotlinx.coroutines.flow.StateFlow<Boolean>
    /**
     * 갱신에 실패한 계정의 로컬 세션 정리가 끝났음을 현재 구독자에게 알린다.
     * 직접 로그아웃하거나 탈퇴한 경우에는 발행하지 않는다. 앱 시작 시 안내는
     * 구독 시점에 의존하지 않도록 스플래시가 자동 로그인 결과로 결정한다.
     */
    val sessionExpirations: Flow<Unit>
    val revision: Flow<Long>
    suspend fun refreshAccessToken(expiredAccessToken: String?): AppResult<String>

    val accessToken: Flow<String?>
    val recentProvider: Flow<String?> get() = provider
    val provider: Flow<String?>
    val userId: Flow<String?>
    suspend fun withdraw(): AppResult<Boolean>
    val nickname: Flow<String?>
    val profileImageUrl: Flow<String?>

    suspend fun rememberGuestBrowse()
    suspend fun isGuestBrowseRemembered(): Boolean
    suspend fun isLoggedIn(): Boolean
    suspend fun updateSession(update: SessionUpdate)
    suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?)
    fun setTransientAccessToken(accessToken: String?)
    suspend fun handleSessionExpirations()
    suspend fun applyProfileAnalytics(revision: Long, profile: kr.bjj_oss.model.UserProfileInfo)
    suspend fun clearSession(userInitiated: Boolean = true)
}
