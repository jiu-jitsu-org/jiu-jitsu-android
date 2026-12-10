package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.data.repository.recordProfileEdit
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

import kr.bjj_oss.profile.model.BeltPromotion

data class AcademyEditorState(val saving: Boolean = false, val error: Int? = null)
data class AcademyResult(val message: Int? = null, val failed: Boolean = false,
                         val promotion: BeltPromotion? = null, val photo: String? = null)

@HiltViewModel
class ModifyAcademyViewModel @Inject constructor(
    private val repository: CommunityRepository,
    private val analytics: AnalyticsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AcademyEditorState())
    val state = mutableState.asStateFlow()
    private val results = Channel<AcademyResult>(Channel.BUFFERED)
    val events = results.receiveAsFlow()

    fun edited() = mutableState.update { it.copy(error = null) }

    fun save(name: String, original: String, delete: Boolean = false): Boolean {
        if (state.value.saving || (delete && original.isEmpty())) return false
        val normalized = if (delete) "" else name.trim { academySpace(it) || it == '\u200B' }
        val before = repository.communityProfile.value
        val oldName = if (before == null) original.ifEmpty { null } else before.academyName
        if (!delete) {
            val error = when {
                normalized.isEmpty() -> if (original.isEmpty()) R.string.profile_hint_academy else R.string.academy_empty
                normalized.length > 100 -> R.string.academy_length
                !normalized.all { academySpace(it) || it in '가'..'힣' || it in 'a'..'z' ||
                    it in 'A'..'Z' || it in '0'..'9' || it in "-&.,()'’‘·/ſK" } -> R.string.profile_academy_error
                else -> null
            }
            if (error != null) {
                mutableState.value = AcademyEditorState(error = error)
                return false
            }
        }
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            if (!delete && normalized == oldName) {
                results.send(AcademyResult())
                return@launch
            }
            when (val result = repository.modifyCommunityProfile(
                CommunityProfileUpdate(CommunityProfileField.ACADEMY, academyName = normalized)
            )) {
                is AppResult.Success -> {
                    val saved = result.data
                    analytics.recordProfileEdit("academy", when {
                        normalized.isEmpty() -> "delete"
                        oldName.isNullOrEmpty() -> "add"
                        else -> "edit"
                    })
                    val promotion = before?.let { BeltPromotion.from(it, saved) }
                    val message = when {
                        promotion != null -> null
                        before?.beltRank == null && saved.beltRank != null -> R.string.profile_belt_created
                        oldName == null && saved.academyName != null -> R.string.profile_academy_created
                        oldName != null && saved.academyName == null -> R.string.profile_academy_deleted
                        before?.beltRank != saved.beltRank || before?.beltStripe != saved.beltStripe -> R.string.profile_belt_updated
                        oldName != saved.academyName -> R.string.academy_updated
                        else -> R.string.profile_updated
                    }
                    results.send(AcademyResult(message, promotion = promotion, photo = saved.profileImageUrl))
                }
                is AppResult.Failure -> {
                    analytics.recordErrorShown(result.error)
                    mutableState.update { it.copy(saving = false) }
                    results.send(AcademyResult(if (delete) R.string.academy_delete_failed else R.string.academy_failed, failed = true))
                }
            }
        }
        return true
    }
}

private fun academySpace(c: Char) = Character.isSpaceChar(c) || c in '\t'..'\r' || c == '\u0085'
