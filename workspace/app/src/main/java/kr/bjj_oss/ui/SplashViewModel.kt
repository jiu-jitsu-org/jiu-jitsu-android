package kr.bjj_oss.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.UserRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.SplashModel
import kotlinx.coroutines.flow.first
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.state.toUiError
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Coordinates startup policy and authenticated-session verification for the splash route. */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val bootStrapRepository: BootStrapRepository,
    private val sessionRepository: SessionRepository,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    var splashUiState by mutableStateOf<UiState<SplashModel>>(UiState.Idle)
        private set

    var autoLoginState by mutableStateOf<UiState<Boolean>>(UiState.Idle)
        private set

    /**
     * Loads the server's startup policy and hydrates the in-memory request token from DataStore.
     *
     * Both values are required for the next navigation decision. A fabricated bootstrap value
     * would silently bypass force-update policy, so a backend failure is surfaced to the screen.
     */
    suspend fun startFirstLogic() {
        splashUiState = UiState.Loading
        when (val result = bootStrapRepository.getBootStrapInfo()) {
            is AppResult.Success -> {
                val loggedIn = sessionRepository.isLoggedIn()
                if (!loggedIn) {
                    analytics.setAccount(null, null, null)
                    analytics.record("session_restore", mapOf("result" to "guest"))
                }
                splashUiState = UiState.Success(
                    SplashModel(
                        bootStrapInfo = result.data,
                        autoLogin = loggedIn,
                    ),
                )
            }

            is AppResult.Failure -> {
                // iOS는 버전 확인과 자동 로그인을 함께 돌려 버전 확인이 실패해도 세션 복원 결과를 남긴다.
                // 안드는 자동 로그인을 시작하지 못하므로 같은 연결 실패로 남긴다(저장된 로그인이 없으면 guest).
                val loggedIn = sessionRepository.isLoggedIn()
                analytics.record("session_restore", mapOf("result" to when {
                    !loggedIn -> "guest"
                    result.error.isTimeout() -> "timeout"
                    else -> "fail"
                }))
                splashUiState = result.error.toUiError()
            }
        }
    }

    // 프로세스가 종료된 뒤에는 iOS처럼 저장된 refresh 토큰으로 먼저 인증한다.
    // 화면 재생성이나 웹과의 동시 요청은 같은 갱신 결과를 재사용한다.
    suspend fun tryAutoLogin() {
        autoLoginState = UiState.Loading
        val access = sessionRepository.accessToken.first()
        if (access.isNullOrBlank()) {
            autoLoginState = UiState.Success(false)
            return
        }
        when (val result = sessionRepository.refreshAccessToken(access)) {
            is AppResult.Success -> {
                // 프로필 조회는 표시 정보 보강용이다. 조회 실패로 인증된 세션을 삭제하지 않는다.
                val profile = userRepository.getUserProfileInfo()
                if (profile is AppResult.Success) {
                    sessionRepository.updateCachedProfile(profile.data.nickname, profile.data.profileImageUrl)
                }
                val loggedIn = sessionRepository.isLoggedIn()
                analytics.record("session_restore", mapOf("result" to if (loggedIn) "ok" else "fail"))
                autoLoginState = UiState.Success(loggedIn)
            }
            is AppResult.Failure -> {
                val error = result.error
                analytics.record("session_restore", mapOf("result" to if (error.isTimeout()) "timeout" else "fail"))
                // 세션 삭제는 요청 당시 계정을 확인하는 저장소에서만 수행한다.
                autoLoginState = if (error.sessionExpired) {
                    UiState.Success(false)
                } else error.toUiError()
            }
        }
    }

    /** Platform-specific store navigation remains a deliberate app-layer responsibility. */
    fun openGooglePlayStore() {
        // TODO: Route an intent through the screen so this ViewModel remains Context-free.
    }

    /** Version comparison will use the bootstrap policy once the store-update flow is implemented. */
    fun isNeedAppUpdate(): Boolean = false
}

/** 응답을 기다리다 끊긴 실패(소켓 · 호출 시간 초과, 408). session_restore의 timeout. */
internal fun kr.bjj_oss.model.AppError.isTimeout() = timedOut || httpCode == 408
