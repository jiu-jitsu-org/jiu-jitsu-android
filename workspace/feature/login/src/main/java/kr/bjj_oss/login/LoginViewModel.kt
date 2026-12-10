package kr.bjj_oss.login

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.kakao.sdk.common.model.ApiError
import com.kakao.sdk.common.model.AuthError
import com.kakao.sdk.common.model.AuthErrorCause
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.user.UserApiClient
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.ErrorShownType
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.SnsLoginRepository
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.login.model.LoginType
import kr.bjj_oss.login.model.SnsLoginSucceedType
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.SessionUpdate
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.state.toUiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Owns provider sign-in and converts its credential into an application session. */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val analytics: AnalyticsRepository,
    private val snsLoginRepository: SnsLoginRepository,
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    internal val recentProvider = sessionRepository.recentProvider

    var loginType by mutableStateOf(LoginType.GOOGLE)
        private set

    // 이 화면 구성 동안 보인 로그인 흐름 화면(이름/section → 층). 화면을 떠나면(leaveScreen) 비운다.
    private val shownScreens = mutableMapOf<String, Int>()

    /**
     * 로그인 흐름의 화면 기록(screen_view). 위에 뜬 약관 시트 · 약관이 닫혀 아래 화면이 다시 보이면 from=back(iOS).
     * 아래 화면이 보이면 그 위 화면은 닫힌 것이라 잊는다(다시 열면 처음 보이는 것).
     */
    internal fun recordScreen(parameters: Map<String, String>) {
        val level = when (parameters["screen_name"]) { "login" -> 0; "signup_terms" -> 1; else -> 2 }
        shownScreens.entries.removeAll { it.value > level }
        val key = "${parameters["screen_name"]}/${parameters["section"].orEmpty()}"
        val shownAgain = shownScreens.put(key, level) != null && parameters["from"] != "resume"
        analytics.record("screen_view", if (shownAgain) parameters + ("from" to "back") else parameters)
    }

    // Provider credentials are scoped to this ViewModel instance. They are neither saved in
    // Compose state nor attached to singleton provider objects, which limits accidental exposure.
    internal var restoredAccount = false
        private set
    private var generation = 0
    private var signupOpen = false

    private var loginEntry: String? = null
    private var providerPending = false

    fun leaveScreen() { generation++; providerPending = false; shownScreens.clear() }

    fun enterLogin(sheetOpen: Boolean) { if (!sheetOpen && loginUiState !is UiState.Success) signupOpen = false }

    fun dismissSignup() {
        signupOpen = false
        sessionRepository.setTransientAccessToken(null)
    }

    private fun accepts(attempt: Int) = attempt == generation && !signupOpen &&
        loginUiState !is UiState.Loading && loginUiState !is UiState.Success

    private fun failed(reason: String = "sns_error") {
        providerPending = false
        analytics.record("login_fail", mapOf("method" to loginType.type.lowercase(), "reason" to reason))
        // SNS 단계 실패는 서버 코드가 없어 종류를 모른다(iOS도 SNS 오류는 unknown).
        analytics.recordErrorShown(ErrorShownType.UNKNOWN)
        loginUiState = UiState.Error(message = "", retryable = true)
    }

    fun consumeError() {
        if (loginUiState is UiState.Error) loginUiState = UiState.Idle
    }

    var loginUiState by mutableStateOf<UiState<SnsLoginSucceedType>>(UiState.Idle)
        private set

    /**
     * 가입 시트 열기와 홈 이동에 쓰이는 성공 결과를 한 번 전달한다. ViewModel이 화면 재생성 후에도
     * 살아 있을 때 이전 결과로 이동을 반복하거나 사용자가 닫은 시트를 다시 여는 일을 방지한다.
     */
    internal fun consumeLoginSuccess(): SnsLoginSucceedType? {
        val state = loginUiState
        if (state !is UiState.Success) return null
        loginUiState = UiState.Idle
        return state.result
    }

    /** Development helper retained for the existing test server flow. */
    fun startKakaoTestLogin() {
        if (BuildConfig.DEBUG && accepts(generation)) exchange(LoginType.KAKAO_ACCOUNT, "kakaoTest")
    }

    fun recordGuestStart() = analytics.record("guest_start", emptyMap())

    fun startSnsLogin(context: Context, provider: LoginType, from: String, reason: String? = null) {
        if (providerPending || !accepts(generation) || provider == LoginType.APPLE) return
        providerPending = true
        loginType = provider
        loginEntry = from
        analytics.record("login_start", buildMap {
            put("method", provider.type.lowercase())
            put("from", from)
            reason?.let { put("reason", it) }
        })
        when (provider) {
            LoginType.KAKAO_ACCOUNT -> loginWithKakaoTalk(context, generation)
            LoginType.GOOGLE -> signInWithGoogle(context, generation)
            // TODO: iOS Primary App ID에 연결한 Services ID와 환경별 HTTPS Return URL을 Apple에 등록한다.
            // 서버는 Team ID·Key ID·서버 보관 개인키로 code를 교환하고 state, nonce, ID 토큰을 검증한다.
            // Android는 브라우저 인증 후 앱 복귀·취소를 처리하고 기존 세션 시작 또는 신규 가입 흐름에 연결한다.
            LoginType.APPLE -> Unit
        }
    }

    private fun buildGoogleIdOption(
        webClientId: String,
        nonce: String? = null,
    ): GetGoogleIdOption = GetGoogleIdOption.Builder()
        // The backend validates a token minted for the web OAuth client, not the Android client.
        .setServerClientId(webClientId)
        .setFilterByAuthorizedAccounts(false)
        .setAutoSelectEnabled(true)
        .apply { nonce?.let(::setNonce) }
        .build()

    private fun signInWithGoogle(context: Context, attempt: Int) {
        val credentialManager = CredentialManager.create(context)
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(buildGoogleIdOption(BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID))
            .build()

        viewModelScope.launch {
            try {
                val credential = credentialManager.getCredential(context, request).credential
                if (!accepts(attempt)) return@launch
                if (
                    credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    exchange(LoginType.GOOGLE, googleCredential.idToken)
                } else failed()
            } catch (_: GetCredentialCancellationException) {
                if (accepts(attempt)) cancelled()
                return@launch
            } catch (_: GetCredentialException) {
                if (accepts(attempt)) failed()
            } catch (_: com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException) {
                if (accepts(attempt)) failed()
            }
        }
    }

    private fun loginWithKakaoTalk(context: Context, attempt: Int) {
        val accountCallback: (OAuthToken?, Throwable?) -> Unit = { token, error ->
            if (accepts(attempt)) {
                if (token != null && error == null) exchange(LoginType.KAKAO_ACCOUNT, token.accessToken)
                else if (error is ClientError && error.reason == ClientErrorCause.Cancelled) cancelled() else failed(kakaoFailReason(error))
            }
        }

        if (UserApiClient.instance.isKakaoTalkLoginAvailable(context)) {
            UserApiClient.instance.loginWithKakaoTalk(context, callback = accountCallback)
        } else {
            UserApiClient.instance.loginWithKakaoAccount(context, callback = accountCallback)
        }
    }

    private fun cancelled() {
        providerPending = false
        analytics.record("login_fail", mapOf("method" to loginType.type.lowercase(), "reason" to "cancel"))
    }

    private fun exchange(provider: LoginType, credential: String) {
        providerPending = false
        generation++
        loginType = provider
        loginUiState = UiState.Loading
        viewModelScope.launch {
            when (
                val result = snsLoginRepository.login(
                    snsProvider = loginType.type,
                    token = credential,
                )
            ) {
                is AppResult.Success -> {
                    val loginInfo = result.data
                    if (loginInfo.isNewUser) {
                        // The temporary token authorizes sign-up only and intentionally remains
                        // memory-only until the backend returns a durable session.
                        if (loginInfo.tempToken.isBlank()) { failed("server_error"); return@launch }
                        signupOpen = true
                        sessionRepository.setTransientAccessToken(loginInfo.tempToken)
                        loginUiState = UiState.Success(SnsLoginSucceedType.SIGN_UP)
                    } else {
                        if (loginInfo.accessToken.isBlank() || loginInfo.refreshToken.isBlank()) { failed("server_error"); return@launch }
                        sessionRepository.updateSession(
                            SessionUpdate(
                                accessToken = loginInfo.accessToken,
                                refreshToken = loginInfo.refreshToken,
                                nickname = loginInfo.userInfo?.nickname,
                                profileImageUrl = loginInfo.userInfo?.profileImageUrl,
                                userId = loginInfo.userInfo?.userId,
                                analyticsId = loginInfo.userInfo?.analyticsId,
                                accountType = loginInfo.userInfo?.accountType,
                                provider = provider.type,
                            ),
                        )
                        analytics.record("login", mapOf("method" to provider.type.lowercase(), "restored" to loginInfo.deactivatedWithinGrace.toString()) + listOfNotNull(loginEntry?.let { "from" to it }).toMap())
                        restoredAccount = loginInfo.deactivatedWithinGrace
                        loginUiState = UiState.Success(SnsLoginSucceedType.SIGN_IN)
                    }
                }

                is AppResult.Failure -> {
                    analytics.record("login_fail", mapOf("method" to provider.type.lowercase(), "reason" to serverLoginFailReason(result.error)))
                    analytics.recordErrorShown(result.error)
                    loginUiState = result.error.toUiError()
                }
            }
        }
    }

}

/** 서버 로그인 단계 실패의 login_fail reason. 탈퇴 처리 · 영구 삭제된 계정은 account_problem(iOS loginFailReason). */
internal fun serverLoginFailReason(error: AppError): String =
    if (error.serverCode in setOf("U0004", "U0005")) "account_problem" else "server_error"

/** 카카오 단계 실패의 login_fail reason. 필수 동의 거부는 permission_required, 그 밖의 인증 · API 실패는 account_problem(iOS AuthErrorMapper). */
internal fun kakaoFailReason(error: Throwable?): String = when {
    error is AuthError && error.reason == AuthErrorCause.AccessDenied -> "permission_required"
    error is AuthError || error is ApiError -> "account_problem"
    else -> "sns_error"
}
