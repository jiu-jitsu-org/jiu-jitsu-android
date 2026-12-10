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
