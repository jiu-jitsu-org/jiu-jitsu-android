package kr.bjj_oss.nickname

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.*
import kr.bjj_oss.domain.isValidUserNickName
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.data.repository.recordProfileEdit

@Serializable
data class EditNicknameDestination(val nickname: String)

data class EditNicknameState(
    val input: String = "", val checked: String? = null, val busy: Boolean = false, val error: Int? = null,
    /** 입력을 고쳐야 풀리는 거절(형식 · 중복 · 금칙어) — [수정]을 막고 글자를 회색으로. 일시 오류는 false. */
    val rejected: Boolean = false,
)

sealed interface EditNicknameResult {
    data object Unchanged : EditNicknameResult
    data object Updated : EditNicknameResult
    data class Suspended(val suspension: kr.bjj_oss.model.AccountSuspension) : EditNicknameResult
}

@HiltViewModel
class EditNicknameViewModel @Inject constructor(
    private val users: UserRepository, private val community: CommunityRepository,
    private val session: SessionRepository, private val saved: SavedStateHandle,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(EditNicknameState())
    val state = mutableState.asStateFlow()
    private var original: String? = null
    private var request: Job? = null
    private var generation = 0
    private val completed = Channel<EditNicknameResult>(Channel.BUFFERED)
    val events = completed.receiveAsFlow()
    fun initialize(nickname: String) {
        if (original != null) return
        original = nickname
        mutableState.value = EditNicknameState(input = saved.get<String>("nicknameInput") ?: nickname)
    }
    fun input(value: String) {
        if (state.value.busy && state.value.checked != null) return
        generation++; request?.cancel()
        saved["nicknameInput"] = value
        mutableState.value = EditNicknameState(input = value)
    }
    /** 서버가 닉네임을 거절한 코드(중복 · 형식 · 금칙어)는 입력 검사 실패, 그 밖엔 오류 그대로(iOS handleEditError). */
    private fun recordNicknameError(error: kr.bjj_oss.model.AppError) {
        if (error.accountSuspension == null && nicknameRejection(error.serverCode) != null) analytics.recordNicknameRejected(error.serverCode)
        else analytics.recordErrorShown(error)
    }

    fun submit() {
        val current = state.value
        if (current.busy) return
        if (current.input == original) { viewModelScope.launch { completed.send(EditNicknameResult.Unchanged) }; return }
        if (!Regex("[가-힣a-zA-Z0-9]{2,12}").matches(current.input)) {
            analytics.recordNicknameRejected()
            mutableState.update { it.copy(error = R.string.nickname_title_validate_error, rejected = true) }; return
        }
        val revision = ++generation
        request = viewModelScope.launch {
            mutableState.update { it.copy(busy = true, error = null) }
            if (current.checked != current.input) {
                val result = users.checkNickname(current.input)
                if (revision != generation) return@launch
                when {
                    result is AppResult.Failure -> recordNicknameError(result.error)
                    result is AppResult.Success && !result.data -> analytics.recordNicknameRejected()
                }
                val suspension = (result as? AppResult.Failure)?.error?.accountSuspension
                if (suspension != null) {
                    completed.send(EditNicknameResult.Suspended(suspension))
                    return@launch
                }
                val rejection = when (result) {
                    is AppResult.Success -> if (result.data) null else NicknameRejection.Duplicate
                    is AppResult.Failure -> nicknameRejection(result.error.serverCode)
                }
                mutableState.update { it.copy(busy = false, checked = current.input.takeIf { result is AppResult.Success && result.data },
                    error = rejection?.messageRes ?: if (result is AppResult.Success) null else R.string.nickname_network_error,
                    rejected = rejection != null) }
            } else {
                when (val result = users.updateNickname(current.input)) {
                    is AppResult.Success -> {
                        analytics.recordProfileEdit("nickname", "edit")
                        community.updateCachedNickname(current.input)
                        session.updateCachedProfile(current.input, session.profileImageUrl.first())
                        completed.send(EditNicknameResult.Updated)
                    }
                    is AppResult.Failure -> {
                        recordNicknameError(result.error)
                        val suspension = result.error.accountSuspension
                        if (suspension != null) {
                            completed.send(EditNicknameResult.Suspended(suspension))
                            return@launch
                        }
                        // 확인과 저장 사이에 다른 사람이 가져간 경우 등 — 다음 누름은 저장이 아니라 확인부터 다시 한다.
                        val rejection = nicknameRejection(result.error.serverCode)
                        mutableState.update {
                            if (rejection == null) it.copy(error = R.string.nickname_network_error)
                            else it.copy(checked = null, error = rejection.messageRes, rejected = true)
                        }
                    }
                }
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
