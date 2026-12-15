package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.SocialSessionCleaner
import kr.bjj_oss.data.session.SessionLocalDataSource
import kr.bjj_oss.data.session.TokenRefreshCoordinator
import kr.bjj_oss.data.push.PushRegistrationCoordinator
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.model.SessionUpdate
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import kr.bjj_oss.data.api.UserService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first

internal class SessionRepositoryImpl @Inject constructor(
    private val localDataSource: SessionLocalDataSource,
    private val refreshCoordinator: TokenRefreshCoordinator,
    private val communityRepository: CommunityRepository,
    private val push: PushRegistrationCoordinator,
    private val notices: NoticeRepository,
    private val users: UserService,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
    private val socialSessions: SocialSessionCleaner,
) : SessionRepository {
    private val signedOut = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val explicitlySignedOut: Flow<Boolean> = signedOut
    private val clearingSession = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val isClearingSession: kotlinx.coroutines.flow.StateFlow<Boolean> = clearingSession
    private val expirations = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
    override val sessionExpirations: Flow<Unit> = expirations
    private val accountLock = Mutex()
    override val userId = localDataSource.userId
    override val recentProvider = localDataSource.recentProvider
    override val provider = localDataSource.provider
    override val revision: Flow<Long> = localDataSource.revision
    override suspend fun refreshAccessToken(expiredAccessToken: String?) = refreshCoordinator.refresh(expiredAccessToken, webDelegated = true)

    override val accessToken: Flow<String?> = localDataSource.accessToken
    override val nickname: Flow<String?> = localDataSource.nickname
    override val profileImageUrl: Flow<String?> = localDataSource.profileImageUrl

    override suspend fun rememberGuestBrowse() = localDataSource.rememberGuestBrowse()
    override suspend fun isGuestBrowseRemembered(): Boolean = localDataSource.isGuestBrowseRemembered()
    override suspend fun isLoggedIn(): Boolean = localDataSource.isLoggedIn()

    override suspend fun updateSession(update: SessionUpdate) = accountLock.withLock {
        // A new token may belong to a different account. Clear user-scoped memory before the new
        // session becomes visible so the next screen never renders the previous user's profile.
        // 계정 전환은 이전 계정의 푸시 등록 완료/폐기와 직렬화한다. 최초 로그인은 폐기 없이
        // 세션만 저장하며, revision 관찰자가 새 계정의 등록 Worker를 예약한다.
        push.changeSession(discard = { localDataSource.isLoggedIn() }) {
            communityRepository.clearCachedProfile()
            localDataSource.updateSession(update)
            signedOut.value = false
            clearProfileProperties()
            analytics.setAccount(update.analyticsId, update.accountType, update.provider)
            notices.clearUnread()
        }
    }

    override suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?) {
        localDataSource.updateCachedProfile(nickname, profileImageUrl)
    }

    override fun setTransientAccessToken(accessToken: String?) {
        localDataSource.setTransientAccessToken(accessToken)
    }

    override suspend fun withdraw(): AppResult<Boolean> = accountLock.withLock {
        if (!isLoggedIn() || provider.first().equals("APPLE", ignoreCase = true)) return@withLock AppResult.Success(false)
        val result = safeApiCall { users.withdraw() }.mapEnvelope(requireSuccessCode = false) { it }
        if ((result is AppResult.Success && result.data) ||
            (result is AppResult.Failure && result.error.serverCode == "U0004")) {
            // 탈퇴한 계정의 수단을 로그인 화면에서 '최근 로그인'으로 계속 권하지 않는다.
            clearAccount(logoutOnServer = false, withdrawn = true)
            AppResult.Success(true)
        } else result
    }

    override suspend fun handleSessionExpirations() {
        refreshCoordinator.expirations.collect { expiredRevision ->
            accountLock.withLock {
                // 여러 요청이 같은 만료를 보고하거나 그 사이 재로그인해도 새 계정을 지우지 않는다.
                if (expiredRevision == localDataSource.revision.value && isLoggedIn()) {
                    clearAccount(logoutOnServer = false)
                    // 계정 잠금 안에서 정리를 마친 뒤에만 알린다. 같은 revision의 후속 실패는
                    // 위 조건을 통과하지 못하므로 동시 갱신 요청이 여러 개여도 안내는 한 번이다.
                    expirations.emit(Unit)
                }
            }
        }
    }

    private fun clearProfileProperties() {
        for (key in listOf("belt", "stripes", "has_comp_record", "has_gym", "coach_role")) {
            analytics.setUserProperty(key, null)
        }
    }

    override suspend fun applyProfileAnalytics(revision: Long, profile: kr.bjj_oss.model.UserProfileInfo) = accountLock.withLock {
        if (revision == localDataSource.revision.value && isLoggedIn()) {
            analytics.updateAccount(profile.analyticsId, profile.accountType)
            profile.snsProvider?.lowercase()?.takeIf { it in setOf("google", "kakao", "apple") }?.let { analytics.setUserProperty("login_method", it) }
            analytics.setUserProperty("coach_role", (profile.role == "OWNER").toString())
        }
    }

    override suspend fun clearSession(userInitiated: Boolean) = accountLock.withLock { clearAccount(recordLogout = userInitiated) }

    private suspend fun clearAccount(logoutOnServer: Boolean = true, withdrawn: Boolean = false, recordLogout: Boolean = false) {
        // 설정·웹 로그아웃, 확정된 탈퇴, 현재 세션의 만료가 이 경로를 공유한다.
        // 탈퇴가 거절되면 호출자가 여기로 진입하지 않으므로 앱과 제공자 세션을 함께 유지한다.
        clearingSession.value = true
        try {
            push.changeSession(discard = { true }, logoutOnServer = logoutOnServer) {
                // 서버 로그아웃 호출 여부와 배지 삭제는 독립적이다. 만료와 일반 로그아웃은
                // 이전 버전의 PROVIDER 대체값도 보존하고, 탈퇴가 확정된 경우에만 둘 다 지운다.
                localDataSource.clear(keepProvider = !withdrawn, keepRecentProvider = !withdrawn)
                if (withdrawn) analytics.record("account_delete", emptyMap())
                else if (recordLogout) analytics.record("logout", emptyMap())
                communityRepository.clearCachedProfile()
                if (withdrawn || recordLogout) signedOut.value = true
                clearProfileProperties()
                analytics.setAccount(null, null, null)
                if (withdrawn) analytics.resetAccountData()
                notices.clearUnread()
                // 최근 로그인 배지는 앱에 저장한 표시용 정보이고, SDK는 이전 로그인 상태를 별도로 기억한다.
                // 로컬 정리를 마친 뒤 계정 잠금을 반환하기 전에 두 제공자에 종료를 요청한다.
                // 탈퇴·만료처럼 서버 로그아웃을 생략하는 경로에서도 이 요청은 필요하다.
                socialSessions.clear()
            }
        } finally {
            clearingSession.value = false
        }
    }
}
