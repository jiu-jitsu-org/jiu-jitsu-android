package kr.bjj_oss.nickname

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.*
import kr.bjj_oss.nickname.model.NicknameRejection
import kr.bjj_oss.nickname.model.nicknameRejection
import kr.bjj_oss.model.AppError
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
    val input: String = "", val checked: String? = null, val busy: Boolean = false, val networkError: Boolean = false,
    val rejection: NicknameRejection? = null,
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
        // 확인 결과와 거절 사유는 검사한 문자열에만 유효하다. 새 입력은 중복 확인부터 시작한다.
        mutableState.value = EditNicknameState(input = value)
    }
    private suspend fun handleFailure(error: AppError) {
        val suspension = error.accountSuspension
        if (suspension != null) {
            analytics.recordErrorShown(error)
            completed.send(EditNicknameResult.Suspended(suspension))
            return
        }
        val rejection = error.nicknameRejection()
        if (rejection != null) {
            analytics.recordNicknameRejected(error.serverCode)
            // 확인 직후 다른 사람이 같은 닉네임을 선점하면 저장에서도 중복이 발생한다.
            // 이전 확인 결과를 폐기해 다음 제출이 곧바로 저장 단계로 넘어가지 않게 한다.
            mutableState.update { it.copy(busy = false, checked = null, rejection = rejection) }
        } else {
            analytics.recordErrorShown(error)
            // 일시적인 실패는 checked를 유지한다. 확인 중 실패하면 확인을, 저장 중 실패하면 저장을 재시도한다.
            mutableState.update { it.copy(busy = false, networkError = true) }
        }
    }

    fun submit() {
        val current = state.value
        if (current.busy || current.rejection != null) return
        if (current.input == original) { viewModelScope.launch { completed.send(EditNicknameResult.Unchanged) }; return }
        if (!Regex("[가-힣a-zA-Z0-9]{2,12}").matches(current.input)) {
            analytics.recordNicknameRejected()
            mutableState.update { it.copy(rejection = NicknameRejection.InvalidFormat) }; return
        }
        val revision = ++generation
        request = viewModelScope.launch {
            mutableState.update { it.copy(busy = true, networkError = false) }
            if (current.checked != current.input) {
                val result = users.checkNickname(current.input)
                if (revision != generation) return@launch
                when (result) {
                    is AppResult.Failure -> handleFailure(result.error)
                    is AppResult.Success -> if (result.data) {
                        mutableState.update { it.copy(busy = false, checked = current.input) }
                    } else {
                        analytics.recordNicknameRejected()
                        mutableState.update { it.copy(busy = false, rejection = NicknameRejection.Duplicate) }
                    }
                }
            } else {
                when (val result = users.updateNickname(current.input)) {
                    is AppResult.Success -> {
                        analytics.recordProfileEdit("nickname", "edit")
                        community.updateCachedNickname(current.input)
                        session.updateCachedProfile(current.input, session.profileImageUrl.first())
                        completed.send(EditNicknameResult.Updated)
                        mutableState.update { it.copy(busy = false) }
                    }
                    is AppResult.Failure -> handleFailure(result.error)
                }
            }
        }
    }
}
