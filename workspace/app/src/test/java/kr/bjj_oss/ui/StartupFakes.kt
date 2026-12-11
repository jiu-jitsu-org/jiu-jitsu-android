package kr.bjj_oss.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.AppVersionInfo
import kr.bjj_oss.model.BootStrapInfo
import kr.bjj_oss.model.SessionUpdate
import kr.bjj_oss.system.NetworkMonitor

internal fun policy(min: String, now: String): AppResult<BootStrapInfo> =
    AppResult.Success(BootStrapInfo(AppVersionInfo(minVersion = min, nowVersion = now, needForceUpdate = false)))

// 설치 버전(BuildConfig.VERSION_NAME)과 상관없이 판정이 정해지는 값
internal val UP_TO_DATE = policy("0.0.1", "0.0.1")
internal val RECOMMENDED = policy("0.0.1", "999.0.0")
internal val REQUIRED = policy("999.0.0", "999.0.0")

internal class FakeBootStrap(var answer: suspend () -> AppResult<BootStrapInfo> = { UP_TO_DATE }) : BootStrapRepository {
    var dismissed: String? = null
    var calls = 0
    override val cachedInfo: BootStrapInfo? = null
    override suspend fun getBootStrapInfo(): AppResult<BootStrapInfo> { calls++; return answer() }
    override suspend fun dismissedRecommendedVersion(): String? = dismissed
    override suspend fun dismissRecommendedVersion(version: String) { dismissed = version }
}

internal class FakeAnalytics : AnalyticsRepository {
    val events = mutableListOf<Pair<String, Map<String, String>>>()
    override val enabled = MutableStateFlow(true)
    override fun setAccount(analyticsId: String?, accountType: String?, method: String?) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun updateAccount(analyticsId: String?, accountType: String?) = Unit
    override fun resetAccountData() = Unit
    override fun setEnabled(value: Boolean) { enabled.value = value }
    override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) = Unit
    override fun record(name: String, parameters: Map<String, String>, surface: String) { events += name to parameters }
    fun named(name: String) = events.filter { it.first == name }.map { it.second }
}

internal class FakeNetwork(connected: Boolean) : NetworkMonitor {
    override val isConnected = MutableStateFlow(connected)
}

internal class FakeSessions(token: String? = null) : SessionRepository {
    var refresh: suspend () -> AppResult<String> = { AppResult.Success("new") }
    var refreshCalls = 0
    var guestRemembered = false
    override val isClearingSession = MutableStateFlow(false)
    override val accessToken = MutableStateFlow(token)
    override val revision = MutableStateFlow(0L)
    override val nickname = MutableStateFlow<String?>(null)
    override val profileImageUrl = MutableStateFlow<String?>(null)
    override val provider = MutableStateFlow<String?>(null)
    override val userId = MutableStateFlow<String?>(null)
    override suspend fun refreshAccessToken(expiredAccessToken: String?): AppResult<String> { refreshCalls++; return refresh() }
    override suspend fun withdraw(): AppResult<Boolean> = error("Unused")
    override suspend fun rememberGuestBrowse() = Unit
    override suspend fun isGuestBrowseRemembered(): Boolean = guestRemembered
    override suspend fun isLoggedIn() = !accessToken.value.isNullOrBlank()
    override suspend fun updateSession(update: SessionUpdate) = Unit
    override suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?) = Unit
    override fun setTransientAccessToken(accessToken: String?) = Unit
    override suspend fun handleSessionExpirations() = Unit
    override suspend fun applyProfileAnalytics(revision: Long, profile: kr.bjj_oss.model.UserProfileInfo) = Unit
    override suspend fun clearSession(userInitiated: Boolean) { accessToken.value = null }
}
