package kr.bjj_oss.setting.viewmodel

import kr.bjj_oss.data.repository.*
import kr.bjj_oss.model.BootStrapInfo
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.SessionUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun sessionChangesUpdateVisibleAccountState() = runTest(dispatcher) {
        val sessions = FakeSessions()
        val model = createModel(sessions)
        assertNull(model.uiState.value.isLoggedIn)
        runCurrent()
        assertEquals(false, model.uiState.value.isLoggedIn)
        sessions.accessToken.value = "test-session"
        runCurrent()
        assertEquals(true, model.uiState.value.isLoggedIn)
        sessions.accessToken.value = null
        runCurrent()
        assertEquals(false, model.uiState.value.isLoggedIn)
    }

    @Test fun logoutClearsSessionAndIgnoresRepeatedClicks() = runTest(dispatcher) {
        val sessions = FakeSessions("test-session")
        val model = createModel(sessions)
        runCurrent()
        model.logout()
        model.logout()
        assertTrue(model.uiState.value.isLoggingOut)
        runCurrent()
        assertEquals(1, sessions.clearCalls)
        assertEquals(false, model.uiState.value.isLoggedIn)
        assertFalse(model.uiState.value.isLoggingOut)
    }

    @Test fun failedLogoutRetainsSessionAndAllowsRetry() = runTest(dispatcher) {
        val sessions = FakeSessions("test-session")
        sessions.failClear = true
        val model = createModel(sessions)
        runCurrent()
        model.logout()
        runCurrent()
        assertTrue(model.uiState.value.logoutFailed)
        assertEquals(true, model.uiState.value.isLoggedIn)
        assertFalse(model.uiState.value.isLoggingOut)
        sessions.failClear = false
        model.logout()
        runCurrent()
        assertFalse(model.uiState.value.logoutFailed)
        assertEquals(false, model.uiState.value.isLoggedIn)
    }

    @Test fun guestCannotInvokeLogout() = runTest(dispatcher) {
        val sessions = FakeSessions()
        val model = createModel(sessions)
        runCurrent()
        model.logout()
        runCurrent()
        assertEquals(0, sessions.clearCalls)
    }

    private fun createModel(sessions: SessionRepository) = SettingViewModel(sessions,
        object : BootStrapRepository {
            override val cachedInfo: BootStrapInfo? = null
            override suspend fun getBootStrapInfo(): AppResult<BootStrapInfo> = error("Unused")
        },
        object : AnalyticsRepository {
            override fun setAccount(analyticsId: String?, accountType: String?, method: String?) = Unit
            override fun setUserProperty(name: String, value: String?) = Unit
            override fun updateAccount(analyticsId: String?, accountType: String?) = Unit
            override fun resetAccountData() = Unit
            override val enabled = MutableStateFlow(true)
            override fun setEnabled(value: Boolean) { enabled.value = value }
            override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) = Unit
            override fun record(name: String, parameters: Map<String, String>, surface: String) = Unit
        },
        object : WebSessionRepository {
            override val tokenRotations = kotlinx.coroutines.flow.emptyFlow<Long>()
            override val origin = ""
            override val debuggingEnabled = false
            override suspend fun validToken() = AppResult.Success(null)
            override suspend fun prepare() = AppResult.Success(null)
        },
    )

    private class FakeSessions(token: String? = null) : SessionRepository {
        override val isClearingSession = kotlinx.coroutines.flow.MutableStateFlow(false)
        override val accessToken = MutableStateFlow(token)
        override val revision = MutableStateFlow(0L)
        override val nickname = MutableStateFlow<String?>(null)
        override val profileImageUrl = MutableStateFlow<String?>(null)
        override val provider = MutableStateFlow<String?>(null)
        override val userId = MutableStateFlow<String?>(null)
        override suspend fun withdraw(): AppResult<Boolean> = error("Unused")
        var failClear = false
        var clearCalls = 0
        override suspend fun rememberGuestBrowse() = Unit
        override suspend fun isGuestBrowseRemembered(): Boolean = false
        override suspend fun isLoggedIn() = !accessToken.value.isNullOrBlank()
        override suspend fun handleSessionExpirations() = Unit
        override suspend fun applyProfileAnalytics(revision: Long, profile: kr.bjj_oss.model.UserProfileInfo) = Unit
        override suspend fun clearSession(userInitiated: Boolean) {
            clearCalls++
            if (failClear) error("Test persistence failure")
            accessToken.value = null
        }
        override suspend fun refreshAccessToken(expiredAccessToken: String?): AppResult<String> = error("Unused")
        override suspend fun updateSession(update: SessionUpdate) = Unit
        override suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?) = Unit
        override fun setTransientAccessToken(accessToken: String?) = Unit
    }
}
