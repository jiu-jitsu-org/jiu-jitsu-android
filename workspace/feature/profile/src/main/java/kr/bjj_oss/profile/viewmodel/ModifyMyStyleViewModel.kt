package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.data.repository.recordProfileEdit
import kr.bjj_oss.model.CommunityProfileField
import kr.bjj_oss.model.CommunityProfileUpdate
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.toPosition
import kr.bjj_oss.model.toTechnique
import kr.bjj_oss.model.toSubmission
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.EditorResult
import kr.bjj_oss.profile.model.MyStyleSection
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StyleEditorState(
    val page: Int = 0,
    val selected: String? = null,
    val belt: BELT_RANK? = null,
    val saving: Boolean = false,
    val error: Boolean = false,
    val ready: Boolean = false,
)

@HiltViewModel
class ModifyMyStyleViewModel @Inject constructor(
    private val repository: CommunityRepository,
    private val saved: SavedStateHandle,
    private val analytics: AnalyticsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StyleEditorState())
    val state = mutableState.asStateFlow()
    private val results = Channel<EditorResult>(Channel.BUFFERED)
    val events = results.receiveAsFlow()
    private var all = false
    private var initialized = false

    fun initialize(type: String) {
        if (initialized) return
        initialized = true
        viewModelScope.launch { load(type) }
    }

    private suspend fun load(type: String) {
        if (repository.communityProfile.value == null) {
            mutableState.update { it.copy(saving = true) }
            if (repository.getCommunityProfile() is AppResult.Failure) {
                mutableState.update { it.copy(saving = false, error = true) }
                initialized = false
                return
            }
        }
        all = type == "all"
        val page = saved.get<Int>("stylePage") ?: MyStyleSection.initialPage(type)
        mutableState.value = currentPage(page).copy(
            selected = if (saved.get<Boolean>("selectionEdited") == true) saved["styleSelection"] else currentSelection(page),
        )
    }

    private fun currentSelection(page: Int, best: Boolean = false): String? = repository.communityProfile.value?.let {
        when (page) {
            0 -> if (best) it.bestPosition?.name else it.favoritePosition?.name
            1 -> if (best) it.bestTechnique?.name else it.favoriteTechnique?.name
            else -> if (best) it.bestSubmission?.name else it.favoriteSubmission?.name
        }
    }

    private fun currentPage(page: Int) = StyleEditorState(
        page = page,
        selected = currentSelection(page),
        belt = repository.communityProfile.value?.beltRank,
        ready = true,
    )

    fun select(wire: String?) {
        val before = state.value
        if (!before.ready || before.saving || wire == before.selected) return
        // null도 명시적인 편집값이므로 프로세스 복원용 플래그를 별도로 둔다.
        saved["selectionEdited"] = true
        saved["styleSelection"] = wire
        mutableState.update { it.copy(selected = wire, error = false) }
    }

    private fun moveTo(page: Int) {
        saved["stylePage"] = page
        saved["selectionEdited"] = false
        mutableState.value = currentPage(page)
    }

    fun back(close: () -> Unit) {
        val current = state.value
        if (current.saving) return
        if (all && current.page > 0) moveTo(current.page - 1) else close()
    }

    fun completeSelection() {
        val before = state.value
        if (before.saving || !before.ready) return
        mutableState.update { it.copy(saving = true, error = false) }
        viewModelScope.launch {
            if (before.selected == currentSelection(before.page)) {
                // 고른 값이 그대로면 저장하지 않는다. 수정은 안내 없이 닫고, 등록 흐름은 다음 단계로(iOS QA A6-9).
                if (all) advance(before.page) else results.send(EditorResult())
                return@launch
            }
            // 선택한 분류의 기존 특기를 함께 보내고 최애만 변경한다.
            val best = currentSelection(before.page, best = true)
            val update = when (before.page) {
                0 -> CommunityProfileUpdate(
                    CommunityProfileField.POSITION,
                    bestPosition = best.toPosition(),
                    favoritePosition = before.selected.toPosition(),
                )
                1 -> CommunityProfileUpdate(
                    CommunityProfileField.TECHNIQUE,
                    bestTechnique = best.toTechnique(),
                    favoriteTechnique = before.selected.toTechnique(),
                )
                else -> CommunityProfileUpdate(
                    CommunityProfileField.SUBMISSION,
                    bestSubmission = best.toSubmission(),
                    favoriteSubmission = before.selected.toSubmission(),
                )
            }
            val previous = currentSelection(before.page)
            when (val result = repository.modifyCommunityProfile(update)) {
                is AppResult.Failure -> {
                    analytics.recordErrorShown(result.error)
                    mutableState.update { it.copy(saving = false, error = true) }
                }
                is AppResult.Success -> {
                    // 첫 설정(단계마다 하나씩)은 add, 바꾼 것은 edit(iOS register · edit).
                    analytics.recordProfileEdit(MyStyleSection.of(before.page), if (previous == null) "add" else "edit")
                    advance(before.page)
                }
            }
        }
    }

    private suspend fun advance(page: Int) {
        if (all && page < 2) {
            moveTo(page + 1)
        } else if (all) {
            // 세 단계 모두 '없음'이면 저장된 게 없으니 알리지 않는다.
            results.send(EditorResult(R.string.profile_all_styles_saved.takeIf { savedCategories().isNotEmpty() }))
        } else {
            results.send(EditorResult(when (page) {
                0 -> R.string.profile_position_saved
                1 -> R.string.profile_technique_saved
                else -> R.string.profile_submission_saved
            }))
        }
    }

    /** 등록 흐름 [나중에]: 앞 단계는 이미 저장돼 있으니 프로필에 남은 분류만 알린다(없으면 안내 없이 닫기). */
    fun skip() {
        if (state.value.saving) return
        val saved = savedCategories()
        results.trySend(if (saved.isEmpty()) EditorResult() else EditorResult(R.string.profile_styles_saved, saved))
    }

    private fun savedCategories(): List<Int> = repository.communityProfile.value?.let { profile ->
        listOfNotNull(
            R.string.profile_position.takeIf { profile.favoritePosition != null },
            R.string.profile_technique.takeIf { profile.favoriteTechnique != null },
            R.string.profile_submission.takeIf { profile.favoriteSubmission != null },
        )
    }.orEmpty()
}
