package kr.bjj_oss.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.state.toUiError

/** 자동 로그인 완료 결과. 저장된 세션의 만료가 확인된 경우에만 첫 화면에 이유를 전달한다.
 * 연결 오류와 서버 장애는 UiState.Error에 남겨 스플래시에서 재시도할 수 있게 한다.
 */
enum class RestoredSession { Authenticated, Guest, Expired }

/** Coordinates startup policy and authenticated-session verification for the splash route. */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
) : ViewModel() {

    var autoLoginState by mutableStateOf<UiState<RestoredSession>>(UiState.Idle)
        private set

    suspend fun isGuestBrowseRemembered() = sessionRepository.isGuestBrowseRemembered()

    // 프로세스가 종료된 뒤에는 iOS처럼 저장된 refresh 토큰으로 먼저 인증한다.
    // 화면 재생성이나 웹과의 동시 요청은 같은 갱신 결과를 재사용한다.
    fun tryAutoLogin() {
        if (autoLoginState == UiState.Loading) return
        autoLoginState = UiState.Loading
        // 별도 작업에서 갱신을 마쳐야 서버가 회전한 일회용 토큰 쌍을 저장할 수 있다.
        // 10초 뒤에는 await만 끝낸다. 늦은 응답이 재시도 안내를 덮어쓰지 않는다.
        val restoration = viewModelScope.async { restoreSession() }
        viewModelScope.launch {
            autoLoginState = withTimeoutOrNull(10_000) { restoration.await() }
                ?: UiState.Error(message = "", retryable = true)
        }
    }

    private suspend fun restoreSession(): UiState<RestoredSession> {
        val access = sessionRepository.accessToken.first()
        if (access.isNullOrBlank()) {
            analytics.setAccount(null, null, null)
            analytics.record("session_restore", mapOf("result" to "guest"))
            return UiState.Success(RestoredSession.Guest)
        }
        return when (val result = sessionRepository.refreshAccessToken(access)) {
            is AppResult.Success -> {
                // 홈 전환은 갱신 결과로 결정한다. 프로필 캐시는 홈 진입 후 별도로 보강하므로
                // 프로필 서버의 지연이나 403 U0001이 앱 시작을 막지 않는다.
                val loggedIn = sessionRepository.isLoggedIn()
                analytics.record("session_restore", mapOf("result" to if (loggedIn) "ok" else "fail"))
                UiState.Success(if (loggedIn) RestoredSession.Authenticated else RestoredSession.Guest)
            }
            is AppResult.Failure -> {
                val error = result.error
                analytics.record("session_restore", mapOf("result" to if (error.timedOut) "timeout" else "fail"))
                // 세션 삭제는 요청 당시 계정을 확인하는 저장소에서만 수행한다.
                if (error.sessionExpired) {
                    UiState.Success(RestoredSession.Expired)
                } else error.toUiError()
            }
        }
    }
}
