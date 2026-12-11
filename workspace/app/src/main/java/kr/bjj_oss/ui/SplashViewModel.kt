package kr.bjj_oss.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kr.bjj_oss.BuildConfig
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.AppUpdateRequirement
import kr.bjj_oss.model.requirement
import kr.bjj_oss.system.ApplicationScope
import kr.bjj_oss.system.NetworkMonitor
import kr.bjj_oss.ui.update.UpdatePromptType
import kr.bjj_oss.ui.update.recordUpdatePrompt

sealed interface SplashDialog {
    data object ConnectionFailed : SplashDialog
    data class RecommendedUpdate(val version: String) : SplashDialog
}

data class SplashUiState(val dialog: SplashDialog? = null)

sealed interface SplashEffect {
    data object EnterHome : SplashEffect
    data class Unauthenticated(val guestRemembered: Boolean) : SplashEffect
    /** Stay on the splash; the app root shows the blocking update prompt. */
    data object UpdateRequired : SplashEffect
}

/**
 * Runs the launch checks like iOS `SplashFeature`: the version check (at most 3 s, failure means
 * up to date) and the stored-session refresh (at most 10 s) start together, then one decision is
 * made. Only a session-ending server code leads to the login screen; any other failure keeps the
 * tokens and asks to retry.
 */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val bootStrapRepository: BootStrapRepository,
    private val sessionRepository: SessionRepository,
    private val analytics: AnalyticsRepository,
    private val networkMonitor: NetworkMonitor,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val state = MutableStateFlow(SplashUiState())
    val uiState: StateFlow<SplashUiState> = state.asStateFlow()
    private val events = Channel<SplashEffect>(Channel.BUFFERED)
    val effects: Flow<SplashEffect> = events.receiveAsFlow()

    private var started = false
    private var hasPendingPush = false
    private var refresh: Deferred<AppResult<String>>? = null
    private var connectionWatch: Job? = null
    private var recommendedLogin: StartupLogin? = null

    /** Starts once per ViewModel, so recomposition and rotation do not repeat the checks. */
    fun start() {
        if (started) return
        started = true
        launchChecks()
    }

    /** A push opened the app (also during the checks): skip the recommended prompt and go to the post. */
    fun notePendingPush() {
        hasPendingPush = true
    }

    /** [다시 시도] and the automatic retry. Ignored once the prompt is gone (late tap after an auto retry). */
    fun retry() {
        if (state.value.dialog != SplashDialog.ConnectionFailed) return
        connectionWatch?.cancel()
        connectionWatch = null
        state.value = SplashUiState()
        // 같은 연결 실패로 버전 확인도 '최신'으로 넘겼을 수 있어 둘 다 다시 한다 — 꼭 필요한 업데이트를 건너뛰지 않게.
        launchChecks()
    }

    /** The screen opens the store; the app still continues so the user returns to a working app. */
    fun recommendedUpdateTapped() = answerRecommended(later = false)

    fun recommendedLaterTapped() = answerRecommended(later = true)

    private fun answerRecommended(later: Boolean) {
        val dialog = state.value.dialog as? SplashDialog.RecommendedUpdate ?: return
        val login = recommendedLogin ?: return
        recommendedLogin = null
        state.value = SplashUiState()
        recordUpdatePrompt(if (later) "later" else "update")
        viewModelScope.launch {
            if (later) bootStrapRepository.dismissRecommendedVersion(dialog.version)
            proceed(login)
        }
    }

    private fun launchChecks() {
        viewModelScope.launch {
            val version = async { checkVersion() }
            val login = async { restoreSession() }
            val requirement = version.await()
            val session = login.await()
            val dismissed = if (requirement is AppUpdateRequirement.Recommended) {
                bootStrapRepository.dismissedRecommendedVersion()
            } else null
            when (val decision = decideStartup(requirement, session, hasPendingPush, dismissed)) {
                StartupDecision.UpdateRequired -> events.send(SplashEffect.UpdateRequired)
                StartupDecision.ConnectionFailed -> {
                    state.value = SplashUiState(SplashDialog.ConnectionFailed)
                    watchConnectionRestored()
                }
                is StartupDecision.RecommendedUpdate -> {
                    recommendedLogin = session
                    state.value = SplashUiState(SplashDialog.RecommendedUpdate(decision.version))
                    recordUpdatePrompt("view")
                }
                is StartupDecision.Proceed -> proceed(decision.login)
            }
        }
    }

    private suspend fun checkVersion(): AppUpdateRequirement {
        val result = withTimeoutOrNull(VERSION_CHECK_WAIT_MILLIS) { bootStrapRepository.getBootStrapInfo() }
        val policy = (result as? AppResult.Success)?.data?.appVersionInfo ?: return AppUpdateRequirement.UpToDate
        return policy.requirement(BuildConfig.VERSION_NAME)
    }

    private suspend fun restoreSession(): StartupLogin {
        val access = sessionRepository.accessToken.first()
        if (access.isNullOrBlank()) {
            analytics.setAccount(null, null, null)
            analytics.record("session_restore", mapOf("result" to "guest"))
            return StartupLogin.Guest
        }
        // 갱신 토큰은 서버에서 1회용으로 바뀐다. 기다림만 10초에 끊고 요청은 앱 수명에서 끝까지 돌려
        // 늦게 온 새 토큰도 저장되게 한다. 다시 시도는 아직 도는 요청에 합류한다.
        val pending = refresh?.takeIf { it.isActive }
            ?: applicationScope.async { sessionRepository.refreshAccessToken(access) }.also { refresh = it }
        val result = withTimeoutOrNull(AUTO_LOGIN_WAIT_MILLIS) { pending.await() }
        return when (result) {
            null -> {
                analytics.record("session_restore", mapOf("result" to "timeout"))
                StartupLogin.ConnectionFailed
            }
            is AppResult.Success -> {
                val loggedIn = sessionRepository.isLoggedIn()
                analytics.record("session_restore", mapOf("result" to if (loggedIn) "ok" else "fail"))
                if (loggedIn) StartupLogin.Authenticated else StartupLogin.SessionEnded
            }
            is AppResult.Failure -> {
                val error = result.error
                analytics.record("session_restore", mapOf("result" to if (error.timedOut) "timeout" else "fail"))
                // 세션 삭제는 요청 당시 계정을 확인하는 저장소에서만 한다. 그 밖의 실패는 토큰을 지킨다.
                if (error.sessionExpired) StartupLogin.SessionEnded else StartupLogin.ConnectionFailed
            }
        }
    }

    /**
     * While the connection prompt is up, retry once 1 s after the network comes back. If the
     * prompt appeared while connected (5xx, timeout), wait for a disconnect first so a connected
     * device does not loop on the same failure.
     */
    private fun watchConnectionRestored() {
        connectionWatch?.cancel()
        connectionWatch = viewModelScope.launch {
            var sawDisconnected = false
            networkMonitor.isConnected.first { connected ->
                if (!connected) sawDisconnected = true
                connected && sawDisconnected
            }
            // 망이 막 붙은 직후엔 주소 찾기 · 경로가 아직 안 잡혀 또 실패하기 쉽다.
            delay(RECONNECT_RETRY_DELAY_MILLIS)
            retry()
        }
    }

    private suspend fun proceed(login: StartupLogin) {
        events.send(
            when (login) {
                StartupLogin.Authenticated -> SplashEffect.EnterHome
                StartupLogin.Guest -> SplashEffect.Unauthenticated(sessionRepository.isGuestBrowseRemembered())
                StartupLogin.SessionEnded, StartupLogin.ConnectionFailed -> SplashEffect.Unauthenticated(false)
            },
        )
    }

    private fun recordUpdatePrompt(action: String) =
        analytics.recordUpdatePrompt(UpdatePromptType.Optional, action, from = "launch")

    internal companion object {
        const val VERSION_CHECK_WAIT_MILLIS = 3_000L
        const val AUTO_LOGIN_WAIT_MILLIS = 10_000L
        const val RECONNECT_RETRY_DELAY_MILLIS = 1_000L
    }
}
