package kr.bjj_oss.setting.viewmodel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.data.repository.PushTokenClient
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.NoticeSettingInfo
import kr.bjj_oss.model.SessionUpdate
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private val initial = NoticeSettingInfo(
        securityEnabled = true, serviceEnabled = true, communityEnabled = true, marketingEnabled = false,
        competitionEnabled = false, balanceResultEnabled = true,
    )

    @Test fun balanceResultIsOrderedLikeIosAndSentOnlyWhenEdited() = runTest(dispatcher) {
        assertEquals(
            listOf("security", "service", "community", "balance_result", "competition", "marketing"),
            Category.entries.map { it.section },
        )
        val notices = FakeNotices(initial)
        val analytics = FakeAnalytics()
        val model = NotificationViewModel(notices, FakeSessions(), analytics, FakeDevice())
        runCurrent()
        model.enter()
        runCurrent()

        model.change(Category.BalanceResult, false)
        advanceUntilIdle()
        val sent = notices.updates.single()
        assertTrue(sent.includeBalanceResult)
        assertFalse(sent.includeCompetition)
        assertFalse(sent.setting.balanceResultEnabled)
        assertTrue(sent.setting.communityEnabled)
        assertEquals(listOf(mapOf("section" to "balance_result", "state" to "off")), analytics.settingChanges)
        assertEquals(false, model.setting.value?.balanceResultEnabled)
    }

    @Test fun otherSwitchLeavesBalanceResultToServer() = runTest(dispatcher) {
        val notices = FakeNotices(initial)
        val model = NotificationViewModel(notices, FakeSessions(), FakeAnalytics(), FakeDevice())
        runCurrent()
        model.enter()
        runCurrent()

        model.change(Category.Community, false)
        advanceUntilIdle()
        val sent = notices.updates.single()
        assertFalse(sent.includeBalanceResult)
        assertFalse(sent.setting.communityEnabled)
        assertEquals(true, model.setting.value?.balanceResultEnabled)
    }

    @Test fun refreshDuringEditTakesUntouchedBalanceResultFromServer() = runTest(dispatcher) {
        val notices = FakeNotices(initial)
        val model = NotificationViewModel(notices, FakeSessions(), FakeAnalytics(), FakeDevice())
        runCurrent()
        model.enter()
        runCurrent()

        model.change(Category.Community, false)
        // 다른 기기에서 결과 알림을 끈 뒤 다시 조회된 경우
        notices.server = initial.copy(balanceResultEnabled = false)
        model.refresh()
        runCurrent()
        assertEquals(false, model.setting.value?.balanceResultEnabled)
        assertEquals(false, model.setting.value?.communityEnabled)

        advanceUntilIdle()
        assertFalse(notices.updates.single().includeBalanceResult)
    }

    private class Update(val setting: NoticeSettingInfo, val includeCompetition: Boolean, val includeBalanceResult: Boolean)

    private class FakeNotices(var server: NoticeSettingInfo) : NoticeRepository {
        val updates = mutableListOf<Update>()
        override val hasUnread = MutableStateFlow(false)
        override val unreadInvalidations = MutableStateFlow(0L)
        override fun invalidateUnread() = Unit
        override fun clearUnread() = Unit
        override suspend fun getNoticeUnreadCnt(): AppResult<Long?> = AppResult.Success(0L)
        override val settingChanges = MutableSharedFlow<Unit>()
        override fun invalidateSetting() = Unit
        override suspend fun fetchNoticeSetting(): AppResult<NoticeSettingInfo> = AppResult.Success(server)
        override suspend fun updateNoticeSetting(
            setting: NoticeSettingInfo,
            includeCompetition: Boolean,
            includeBalanceResult: Boolean,
            sessionRevision: Long,
        ): AppResult<NoticeSettingInfo> {
            updates += Update(setting, includeCompetition, includeBalanceResult)
            server = setting.copy(
                competitionEnabled = if (includeCompetition) setting.competitionEnabled else server.competitionEnabled,
                balanceResultEnabled = if (includeBalanceResult) setting.balanceResultEnabled else server.balanceResultEnabled,
            )
            return AppResult.Success(server)
        }
    }

    private class FakeAnalytics : AnalyticsRepository {
        val settingChanges = mutableListOf<Map<String, String>>()
        override val enabled = MutableStateFlow(true)
        override fun setAccount(analyticsId: String?, accountType: String?, method: String?) = Unit
        override fun setUserProperty(name: String, value: String?) = Unit
        override fun updateAccount(analyticsId: String?, accountType: String?) = Unit
        override fun resetAccountData() = Unit
        override fun setEnabled(value: Boolean) { enabled.value = value }
        override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) = Unit
        override fun record(name: String, parameters: Map<String, String>, surface: String) {
            if (name == "notification_setting_change") settingChanges += parameters
        }
    }

    private class FakeDevice : PushTokenClient {
        override fun canDisplayNotifications() = true
        override suspend fun token() = ""
        override suspend fun deleteToken() = Unit
        override fun clearNotifications() = Unit
    }

    private class FakeSessions : SessionRepository {
        override val isClearingSession = MutableStateFlow(false)
        override val accessToken = MutableStateFlow<String?>("test-session")
        override val revision = MutableStateFlow(0L)
        override val nickname = MutableStateFlow<String?>(null)
        override val profileImageUrl = MutableStateFlow<String?>(null)
        override val provider = MutableStateFlow<String?>(null)
        override val userId = MutableStateFlow<String?>(null)
        override suspend fun withdraw(): AppResult<Boolean> = error("Unused")
        override suspend fun rememberGuestBrowse() = Unit
        override suspend fun isGuestBrowseRemembered(): Boolean = false
        override suspend fun isLoggedIn() = true
        override suspend fun handleSessionExpirations() = Unit
        override suspend fun applyProfileAnalytics(revision: Long, profile: kr.bjj_oss.model.UserProfileInfo) = Unit
        override suspend fun clearSession(userInitiated: Boolean) = Unit
        override suspend fun refreshAccessToken(expiredAccessToken: String?): AppResult<String> = error("Unused")
        override suspend fun updateSession(update: SessionUpdate) = Unit
        override suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?) = Unit
        override fun setTransientAccessToken(accessToken: String?) = Unit
    }
}
