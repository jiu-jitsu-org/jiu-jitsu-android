package kr.bjj_oss.nickname

import kr.bjj_oss.nickname.model.NicknameRejection
import kr.bjj_oss.nickname.model.nicknameRejection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.ErrorShownType
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.UserRepository
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.domain.isValidUserNickName
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.SessionUpdate
import kr.bjj_oss.nickname.model.NickNameState
import kr.bjj_oss.ui.state.AuthFailureNotice
import kr.bjj_oss.ui.state.authFailureNotice
import kr.bjj_oss.data.repository.RecentErrorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface NickNameAction {
    data class SignUp(val inputNickName: String, val isMarketingAgreed: Boolean, val from: String = "launch") : NickNameAction
    data class ValidateNickName(val inputNickName: String) : NickNameAction
    data object InitNickNameState : NickNameAction
}

/** Handles local syntax validation, server duplication checks, and final account creation. */
@HiltViewModel
class NickNameViewModel @Inject constructor(
    private val recentErrors: RecentErrorRepository,
    private val analytics: AnalyticsRepository,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
) : ViewModel() {
    internal fun recordScreen(parameters: Map<String, String>) = analytics.record("screen_view", parameters)

    private val mutableValidateNickNameState = MutableStateFlow<NickNameState>(NickNameState.Idle)
    val validateNickNameState = mutableValidateNickNameState.asStateFlow()

    private val mutableErrorUiState = MutableStateFlow<AuthFailureNotice?>(null)
    val errorUiState = mutableErrorUiState.asStateFlow()

    private val mutableLoadingUiState = MutableStateFlow(false)
    val loadingUiState = mutableLoadingUiState.asStateFlow()

    private val mutableSubmitting = MutableStateFlow(false)
    val submitting = mutableSubmitting.asStateFlow()
    private var checkJob: Job? = null
    private var checkedNickname: String? = null
    private var uncertainNickname: String? = null

    fun abandonSignup() {
        checkJob?.cancel()
        sessionRepository.setTransientAccessToken(null)
    }

    private var checkGeneration = 0

    fun onAction(action: NickNameAction) {
        if (mutableSubmitting.value) return
        when (action) {
            is NickNameAction.SignUp -> signUp(action.inputNickName, action.isMarketingAgreed, action.from)
            is NickNameAction.ValidateNickName -> validateNickname(action.inputNickName)
            NickNameAction.InitNickNameState -> {
                checkGeneration++
                checkJob?.cancel()
                checkedNickname = null
                mutableErrorUiState.value = null
                mutableLoadingUiState.value = false
                mutableValidateNickNameState.value = NickNameState.Idle
            }
        }
    }

    private fun validateNickname(inputNickName: String) {
        if (inputNickName != kr.bjj_oss.domain.normalizeId(inputNickName) || !inputNickName.isValidUserNickName()) {
            analytics.recordNicknameRejected()
            mutableValidateNickNameState.value = NicknameRejection.InvalidFormat
            return
        }

        // Local validation gives immediate feedback; the backend remains authoritative for
        // uniqueness, so ValidationSuccess is finalized by checkNickname below.
        checkNickname(inputNickName)
    }

    private fun signUp(inputNickName: String, isMarketingAgreed: Boolean, from: String) {
        if (mutableLoadingUiState.value || checkedNickname != inputNickName) return
        mutableSubmitting.value = true
        viewModelScope.launch {
            try {
                beginRequest()
                when (val result = userRepository.signupUser(inputNickName, isMarketingAgreed)) {
                    is AppResult.Success -> {
                        val loginInfo = result.data
                        if (loginInfo.accessToken.isBlank() || loginInfo.refreshToken.isBlank() ||
                            loginInfo.userInfo?.snsProvider.isNullOrBlank()) {
                            uncertainNickname = inputNickName
                            analytics.recordErrorShown(ErrorShownType.UNKNOWN)
                            mutableErrorUiState.value = AuthFailureNotice()
                            return@launch
                        }
                        sessionRepository.updateSession(
                            SessionUpdate(
                                accessToken = loginInfo.accessToken,
                                refreshToken = loginInfo.refreshToken,
                                nickname = loginInfo.userInfo?.nickname ?: inputNickName,
                                profileImageUrl = loginInfo.userInfo?.profileImageUrl,
                                userId = loginInfo.userInfo?.userId,
                                analyticsId = loginInfo.userInfo?.analyticsId,
                                accountType = loginInfo.userInfo?.accountType,
                                provider = loginInfo.userInfo?.snsProvider,
                            ),
                        )
                        analytics.record("sign_up", mapOf("from" to from, "marketing" to isMarketingAgreed.toString(), "method" to loginInfo.userInfo?.snsProvider.orEmpty().lowercase()))
                        mutableValidateNickNameState.value = NickNameState.Succeed(loginInfo.userInfo?.nickname)
                    }

                    is AppResult.Failure -> {
                        val error = result.error
                        val rejection = error.nicknameRejection()
                        when {
                            error.serverCode == "A0003" -> {
                                analytics.recordErrorShown(error)
                                restart(R.string.signup_expired)
                            }
                            // 이전 가입 요청의 결과를 확인하지 못한 채 같은 닉네임으로 다시 제출한 경우다.
                            // R0003 또는 HTTP 500이면 첫 요청에서 계정이 생성됐을 수 있어 재로그인을 안내한다.
                            uncertainNickname == inputNickName &&
                                (rejection == NicknameRejection.Duplicate || error.httpCode == 500) -> {
                                analytics.recordErrorShown(error)
                                restart(R.string.signup_possibly_complete)
                            }
                            rejection != null -> rejectNickname(rejection, error)
                            else -> {
                                if (error.kind in setOf(AppErrorKind.NETWORK, AppErrorKind.SERIALIZATION) ||
                                    error.httpCode in 502..504) uncertainNickname = inputNickName
                                showFailure(error)
                            }
                        }
                    }
                }
            } finally {
                mutableLoadingUiState.value = false
                mutableSubmitting.value = false
            }
        }
    }

    private fun checkNickname(nickName: String) {
        if (mutableLoadingUiState.value) return
        val generation = ++checkGeneration
        checkJob = viewModelScope.launch {
            beginRequest()
            when (val result = userRepository.checkSignupNickname(nickName)) {
                is AppResult.Success -> {
                    if (generation != checkGeneration) return@launch
                    checkedNickname = nickName.takeIf { result.data }
                    if (!result.data) analytics.recordNicknameRejected()
                    mutableValidateNickNameState.value = if (result.data) {
                        NickNameState.ValidationSuccess
                    } else {
                        NicknameRejection.Duplicate
                    }
                }

                is AppResult.Failure -> {
                    if (generation != checkGeneration) return@launch
                    val error = result.error
                    val rejection = error.nicknameRejection()
                    when {
                        error.serverCode == "A0003" -> {
                            analytics.recordErrorShown(error)
                            restart(R.string.signup_expired)
                        }
                        rejection != null -> rejectNickname(rejection, error)
                        else -> showFailure(error)
                    }
                }
            }
            mutableLoadingUiState.value = false
        }
    }

    /** 확인·가입 중 어느 단계에서 거절되든 확인 결과를 지운다. 입력을 고치면 Idle에서 다시 검사한다. */
    private fun rejectNickname(rejection: NicknameRejection, error: AppError) {
        checkedNickname = null
        analytics.recordNicknameRejected(error.serverCode)
        mutableValidateNickNameState.value = rejection
    }

    private fun showFailure(error: AppError) {
        analytics.recordErrorShown(error)
        val notice = error.authFailureNotice()
        recentErrors.record(notice.code)
        mutableErrorUiState.value = notice
    }

    internal fun consumeFailure() { mutableErrorUiState.value = null }

    private fun restart(messageRes: Int) {
        sessionRepository.setTransientAccessToken(null)
        mutableValidateNickNameState.value = NickNameState.Restart(messageRes)
    }

    private fun beginRequest() {
        mutableLoadingUiState.value = true
        mutableErrorUiState.value = null
    }
}

/** 닉네임 입력칸 아래 안내(형식 · 금칙어 · 중복)가 뜸 — 입력 검사 실패(iOS logNicknameRejected). [code]: 서버가 거절한 코드. */
internal fun AnalyticsRepository.recordNicknameRejected(code: String? = null) =
    recordErrorShown(ErrorShownType.VALIDATION, code, "nickname")
