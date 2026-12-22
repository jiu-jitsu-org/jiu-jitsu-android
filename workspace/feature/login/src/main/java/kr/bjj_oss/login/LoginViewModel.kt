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
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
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
import kr.bjj_oss.data.repository.SnsLoginRepository.Outcome
import kr.bjj_oss.ui.R as UiR
import kr.bjj_oss.ui.state.AuthFailureNotice
import kr.bjj_oss.ui.state.authFailureNotice
import kr.bjj_oss.data.repository.RecentErrorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface LoginUiState {
    data object Idle : LoginUiState
    data object Loading : LoginUiState
    data class Success(val result: SnsLoginSucceedType) : LoginUiState
    data class Error(val notice: AuthFailureNotice) : LoginUiState
}

/** Owns provider sign-in and converts its credential into an application session. */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val recentErrors: RecentErrorRepository,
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

    // generation은 같은 로그인 화면에서 먼저 도착한 성공을 수락하는 범위다.
    // 같은 제공자를 다시 눌러도 서로 다른 객체를 만들어 잠금 소유자를 구분한다.
    private class ProviderAttempt(val generation: Int, val entry: String)
    private var pendingAttempt: ProviderAttempt? = null

    fun leaveScreen() {
        generation++
        pendingAttempt = null
        shownScreens.clear()
    }

    internal fun onLoginResumed() = pendingAttempt?.let { returningAttempt ->
        viewModelScope.launch {
            // 화면 복귀 직후에는 SDK의 정상 취소·성공 콜백이 아직 전달 중일 수 있다.
            // 1초 뒤에도 복귀 당시의 요청이 대기 중일 때만 두 로그인 버튼을 다시 허용한다.
            delay(1_000)
            if (pendingAttempt === returningAttempt) pendingAttempt = null
        }
    }

    fun enterLogin(sheetOpen: Boolean) { if (!sheetOpen && loginUiState !is LoginUiState.Success) signupOpen = false }

    fun dismissSignup() {
        signupOpen = false
        sessionRepository.setTransientAccessToken(null)
    }

    private fun accepts(attempt: Int) = attempt == generation && !signupOpen &&
        loginUiState !is LoginUiState.Loading && loginUiState !is LoginUiState.Success

    private fun failed(attempt: ProviderAttempt, failure: ProviderFailure = ProviderFailure.Other) {
        if (pendingAttempt !== attempt) return
        pendingAttempt = null
        analytics.record("login_fail", mapOf("method" to loginType.type.lowercase(), "reason" to failure.analyticsReason))
        // SNS 단계 실패는 서버 코드가 없어 종류를 모른다(iOS도 SNS 오류는 unknown).
        analytics.recordErrorShown(ErrorShownType.UNKNOWN)
        loginUiState = LoginUiState.Error(AuthFailureNotice(failure.messageRes))
    }

    fun consumeError() {
        if (loginUiState is LoginUiState.Error) loginUiState = LoginUiState.Idle
    }

    internal var loginUiState by mutableStateOf<LoginUiState>(LoginUiState.Idle)
        private set

    /**
     * 가입 시트 열기와 홈 이동에 쓰이는 성공 결과를 한 번 전달한다. ViewModel이 화면 재생성 후에도
     * 살아 있을 때 이전 결과로 이동을 반복하거나 사용자가 닫은 시트를 다시 여는 일을 방지한다.
     */
    internal fun consumeLoginSuccess(): SnsLoginSucceedType? {
        val state = loginUiState
        if (state !is LoginUiState.Success) return null
        loginUiState = LoginUiState.Idle
        return state.result
    }

    /** Development helper retained for the existing test server flow. */
    fun startKakaoTestLogin() {
        if (BuildConfig.DEBUG && accepts(generation)) exchange(LoginType.KAKAO_ACCOUNT, "kakaoTest")
    }

    suspend fun rememberGuestBrowse() = sessionRepository.rememberGuestBrowse()

    fun recordGuestStart() = analytics.record("guest_start", emptyMap())

    fun startSnsLogin(context: Context, provider: LoginType, from: String, reason: String? = null) {
        if (pendingAttempt != null || !accepts(generation) || provider == LoginType.APPLE) return
        val attempt = ProviderAttempt(generation, from)
        pendingAttempt = attempt
        loginType = provider
        analytics.record("login_start", buildMap {
            put("method", provider.type.lowercase())
            put("from", from)
            reason?.let { put("reason", it) }
        })
        when (provider) {
            LoginType.KAKAO_ACCOUNT -> loginWithKakaoTalk(context, attempt)
            LoginType.GOOGLE -> signInWithGoogle(context, attempt)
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
        // 이 웹 OAuth 클라이언트 ID가 Google ID 토큰의 수신 대상(aud)이 된다.
        // 기본 요청과 아래 계정 추가 요청에 같은 값을 쓰고, 서버도 해당 값을 허용해야 한다.
        .setServerClientId(webClientId)
        .setFilterByAuthorizedAccounts(false)
        // 평소에는 조건을 만족하면 자동 선택을 허용한다. 세션 종료 시 SocialSessionCleaner가
        // 이전 세션의 종료를 알리며, 다음 요청의 계정 선택 UI는 제공자가 결정한다.
        .setAutoSelectEnabled(true)
        .apply { nonce?.let(::setNonce) }
        .build()

    private fun signInWithGoogle(context: Context, attempt: ProviderAttempt) {
        val credentialManager = CredentialManager.create(context)
        val webClientId = BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(buildGoogleIdOption(webClientId))
            .build()

        viewModelScope.launch {
            try {
                val response = try {
                    credentialManager.getCredential(context, request)
                } catch (_: NoCredentialException) {
                    if (pendingAttempt !== attempt) return@launch
                    val signInRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                        .build()
                    credentialManager.getCredential(context, signInRequest)
                }
                if (!accepts(attempt.generation)) return@launch
                val credential = response.credential
                if (
                    credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    // iOS의 GIDGoogleUser.idToken.tokenString과 같은 Google ID 토큰 원문이다.
                    // 저장소는 이를 sns-login의 accessToken 필드에 담고, 서버가 검증한 뒤 앱 세션을 발급한다.
                    exchange(LoginType.GOOGLE, googleCredential.idToken, attempt.entry)
                } else failed(attempt)
            } catch (_: GetCredentialCancellationException) {
                if (accepts(attempt.generation)) cancelled(attempt)
                return@launch
            } catch (_: GetCredentialException) {
                if (accepts(attempt.generation)) failed(attempt)
            } catch (_: com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException) {
                if (accepts(attempt.generation)) failed(attempt)
            }
        }
    }

    private fun loginWithKakaoTalk(context: Context, attempt: ProviderAttempt) {
        val accountCallback: (OAuthToken?, Throwable?) -> Unit = { token, error ->
            if (accepts(attempt.generation)) {
                if (token != null && error == null) exchange(LoginType.KAKAO_ACCOUNT, token.accessToken, attempt.entry)
                else if (error is ClientError && error.reason == ClientErrorCause.Cancelled) cancelled(attempt) else failed(attempt, kakaoFailure(error))
            }
        }

        if (UserApiClient.instance.isKakaoTalkLoginAvailable(context)) {
            UserApiClient.instance.loginWithKakaoTalk(context, callback = accountCallback)
        } else {
            UserApiClient.instance.loginWithKakaoAccount(context, callback = accountCallback)
        }
    }

    private fun cancelled(attempt: ProviderAttempt) {
        if (pendingAttempt !== attempt) return
        pendingAttempt = null
        analytics.record("login_fail", mapOf("method" to loginType.type.lowercase(), "reason" to "cancel"))
    }

    private fun exchange(provider: LoginType, credential: String, entry: String? = null) {
        // 잠금이 풀린 이전 시도도 성공할 수 있다. 첫 성공이 서버 교환을 시작하면
        // 세대를 바꿔 같은 화면에서 시작한 나머지 SDK 결과를 모두 만료시킨다.
        pendingAttempt = null
        generation++
        loginType = provider
        loginUiState = LoginUiState.Loading
        viewModelScope.launch {
            when (
                val result = snsLoginRepository.login(
                    snsProvider = provider.type,
                    token = credential,
                )
            ) {
                is AppResult.Success -> when (val outcome = result.data) {
                    Outcome.SignupRequired -> {
                        signupOpen = true
                        loginUiState = LoginUiState.Success(SnsLoginSucceedType.SIGN_UP)
                    }
                    is Outcome.SignedIn -> {
                        restoredAccount = outcome.restored
                        analytics.record("login", buildMap {
                            put("method", provider.type.lowercase())
                            put("restored", outcome.restored.toString())
                            entry?.let { put("from", it) }
                        })
                        loginUiState = LoginUiState.Success(SnsLoginSucceedType.SIGN_IN)
                    }
                }

                is AppResult.Failure -> {
                    analytics.record("login_fail", mapOf("method" to provider.type.lowercase(), "reason" to serverLoginFailReason(result.error)))
                    analytics.recordErrorShown(result.error)
                    val notice = result.error.authFailureNotice()
                    recentErrors.record(notice.code)
                    loginUiState = LoginUiState.Error(notice)
                }
            }
        }
    }

}

/** 서버 로그인 단계 실패의 login_fail reason. 탈퇴 처리 · 영구 삭제된 계정은 account_problem(iOS loginFailReason). */
internal fun serverLoginFailReason(error: AppError): String =
    if (error.serverCode in setOf("U0004", "U0005")) "account_problem" else "server_error"

/** 카카오 단계 실패의 login_fail reason. 필수 동의 거부는 permission_required, 그 밖의 인증 · API 실패는 account_problem(iOS AuthErrorMapper). */
internal enum class ProviderFailure(val analyticsReason: String, val messageRes: Int) {
    PermissionRequired("permission_required", UiR.string.auth_kakao_permission),
    KakaoAccount("account_problem", UiR.string.auth_kakao_account),
    Other("sns_error", UiR.string.auth_retry),
}

internal fun kakaoFailure(error: Throwable?): ProviderFailure = when {
    error is AuthError && error.reason == AuthErrorCause.AccessDenied -> ProviderFailure.PermissionRequired
    error is AuthError || error is ApiError -> ProviderFailure.KakaoAccount
    else -> ProviderFailure.Other
}
