package kr.bjj_oss.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.SplashModel
import kotlinx.coroutines.flow.first
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.state.toUiError
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** 자동 로그인 완료 결과. 저장된 세션의 만료가 확인된 경우에만 첫 화면에 이유를 전달한다.
 * 연결 오류와 서버 장애는 UiState.Error에 남겨 스플래시에서 재시도할 수 있게 한다.
 */
enum class RestoredSession { Authenticated, Guest, Expired }

/** Coordinates startup policy and authenticated-session verification for the splash route. */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val bootStrapRepository: BootStrapRepository,
    private val sessionRepository: SessionRepository,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
) : ViewModel() {

    var splashUiState by mutableStateOf<UiState<SplashModel>>(UiState.Idle)
        private set

    var autoLoginState by mutableStateOf<UiState<RestoredSession>>(UiState.Idle)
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
                    result.error.timedOut -> "timeout"
                    else -> "fail"
                }))
                splashUiState = result.error.toUiError()
            }
        }
    }

    suspend fun isGuestBrowseRemembered() = sessionRepository.isGuestBrowseRemembered()

    // 프로세스가 종료된 뒤에는 iOS처럼 저장된 refresh 토큰으로 먼저 인증한다.
    // 화면 재생성이나 웹과의 동시 요청은 같은 갱신 결과를 재사용한다.
    suspend fun tryAutoLogin() {
        autoLoginState = UiState.Loading
        val access = sessionRepository.accessToken.first()
        if (access.isNullOrBlank()) {
            autoLoginState = UiState.Success(RestoredSession.Guest)
            return
        }
        when (val result = sessionRepository.refreshAccessToken(access)) {
            is AppResult.Success -> {
                // 홈 전환은 갱신 결과로 결정한다. 프로필 캐시는 홈 진입 후 별도로 보강하므로
                // 프로필 서버의 지연이나 403 U0001이 앱 시작을 막지 않는다.
                val loggedIn = sessionRepository.isLoggedIn()
                analytics.record("session_restore", mapOf("result" to if (loggedIn) "ok" else "fail"))
                autoLoginState = UiState.Success(if (loggedIn) RestoredSession.Authenticated else RestoredSession.Guest)
            }
            is AppResult.Failure -> {
                val error = result.error
                analytics.record("session_restore", mapOf("result" to if (error.timedOut) "timeout" else "fail"))
                // 세션 삭제는 요청 당시 계정을 확인하는 저장소에서만 수행한다.
                autoLoginState = if (error.sessionExpired) {
                    UiState.Success(RestoredSession.Expired)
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
