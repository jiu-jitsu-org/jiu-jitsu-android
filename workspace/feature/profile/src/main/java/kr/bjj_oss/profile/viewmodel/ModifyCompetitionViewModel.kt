package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Year
import javax.inject.Inject
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.data.repository.recordProfileEdit

enum class CompetitionStep { RESULT, NAME, YEAR, DIVISION, COMPLETE }
data class CompetitionEditorState(
    val step: CompetitionStep = CompetitionStep.RESULT,
    val name: String = "", val year: Int = Year.now().value, val rank: String = "GOLD",
    val uniform: String? = "GI", val belt: String? = null,
    val weight: String = "", val unlimited: Boolean = false, val absolute: Boolean = false,
    val competitionId: Int? = null, val fixedGroup: Boolean = false, val editing: Boolean = false,
    val profileBelt: String? = null, val originalTitle: String = "",
    val savedDivision: Boolean = false, val celebrate: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false, val error: Int? = null,
    val suggestions: List<CompetitionSuggestion> = emptyList(), val searchFailed: Boolean = false,
    val completedEntries: List<CompetitionInfo> = emptyList(),
)

@HiltViewModel
class ModifyCompetitionViewModel @Inject constructor(
    private val repository: CommunityRepository,
    private val changes: kr.bjj_oss.data.repository.ProfileChanges,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow(CompetitionEditorState())
    val state = mutableState.asStateFlow()
    private var initialized = false
    private var original: CompetitionInfo? = null
    private var originalIndex = -1
    private var touched = mutableSetOf<String>()
    private var search: Job? = null
    private var webCompetitionId: Int? = null
    private var analyticsEntry = "my_profile"

    suspend fun initialize(index: Int, key: String?, webName: String?, webYear: Int?, webId: Int?) {
        if (initialized) return
        analyticsEntry = when {
            webId != null || webName != null -> "record"
            key != null -> "division_add"
            else -> "my_profile"
        }
        webCompetitionId = webId
        originalIndex = index
        // 앱 실행 후 MY를 열기 전에 대회 상세에서 진입하면 캐시가 비어 있을 수 있다. 이때는 프로필을 조회해 기본값을 채운다.
        val profile = repository.communityProfile.value ?: run {
            mutableState.update { it.copy(loading = true) }
            when (val result = repository.getCommunityProfile()) {
                is AppResult.Success -> result.data
                is AppResult.Failure -> {
                    // 수정은 선택한 기록(index), 부문 추가는 대회 묶음(key)이 필요하다. 조회 실패 시에는 대상이 남아 있는지 알 수 없다.
                    // initialized를 설정하기 전에 반환해야 같은 화면에서 초기화를 다시 시도할 수 있다.
                    if (index >= 0 || key != null) {
                        mutableState.update { it.copy(loading = false, error = R.string.profile_load_error) }
                        return
                    }
                    // 새 기록은 프로필 조회가 실패해도 띠·체급 기본값을 비워 두고 입력을 시작한다.
                    null
                }
            }
        }
        initialized = true
        val entries = profile?.competitions.orEmpty()
        original = entries.getOrNull(index)
        val group = entries.competitionGroups().find { it.key == key }
        val first = original ?: group?.entries?.lastOrNull()?.value
        val latest = group?.entries?.lastOrNull { it.value.weightBound != null }?.value ?: entries.withIndex().filter { it.value.weightBound != null }
            .maxWithOrNull(compareBy<IndexedValue<CompetitionInfo>> {
                it.value.competitionYear ?: 0
            }.thenBy { it.index })?.value
        if (!saved.contains("competitionInitialized")) {
            saved["linkedYear"] = webYear ?: original?.takeIf { it.competitionId != null }?.competitionYear
            saved["recentWeight"] = latest?.weightLimit
            saved["recentOver"] = latest?.weightBound == CompetitionWeightBound.OVER
        }
        val lastDivision = group?.entries?.lastOrNull()?.value
        val defaults = CompetitionEditorState(
            name = first?.competitionName ?: webName.orEmpty(),
            originalTitle = original?.let { competitionTitle(it.competitionName.orEmpty(), it.competitionYear) }.orEmpty(),
            profileBelt = profile?.beltRank?.name,
            completedEntries = group?.entries.orEmpty().map { it.value },
            year = first?.competitionYear ?: webYear ?: Year.now().value,
            rank = original?.competitionRank?.name ?: "GOLD",
            uniform = if (original != null) original?.uniform?.name else (lastDivision?.uniform
                ?: CompetitionUniform.GI).name,
            belt = if (original != null) original?.belt?.name else (lastDivision?.belt
                ?: profile?.beltRank)?.name,
            weight = (if (original != null) original?.weightLimit else latest?.weightLimit)
                ?.let(::competitionWeightText).orEmpty(),
            unlimited = (if (original != null) original?.weightBound else latest?.weightBound) == CompetitionWeightBound.OVER,
            absolute = original?.absolute ?: false,
            competitionId = first?.competitionId ?: webId,
            fixedGroup = group != null,
            editing = index >= 0,
        )
        touched =
            saved.get<ArrayList<String>>("competitionTouched")?.toMutableSet() ?: mutableSetOf()
        mutableState.value =
            if (saved.get<Boolean>("competitionInitialized") == true) defaults.copy(
                fixedGroup = saved["fixedGroup"] ?: defaults.fixedGroup,
                savedDivision = saved["savedDivision"] ?: false,
                step = CompetitionStep.entries.getOrElse(
                    saved.get<Int>("competitionStep") ?: 0
                ) { CompetitionStep.RESULT },
                name = saved.get<String>("competitionName").orEmpty(),
                year = saved["competitionYear"] ?: defaults.year,
                rank = saved["competitionRank"] ?: defaults.rank,
                uniform = saved["competitionUniform"],
                belt = saved["competitionBelt"],
                weight = saved.get<String>("competitionWeight").orEmpty(),
                unlimited = saved["competitionUnlimited"] ?: false,
                absolute = saved["competitionAbsolute"] ?: false,
                competitionId = saved["competitionId"],
                completedEntries = entries.filter {
                    it.competitionYear == saved.get<Int>("competitionYear") && it.competitionName == saved.get<String>(
                        "competitionName"
                    )
                },
            ) else defaults
        // 변경 안내는 지정한 기록이나 묶음이 프로필 목록에 없을 때 표시한다. 새 기록에는 확인할 대상이 없다.
        if (index >= 0 && original == null || key != null && group == null)
            mutableState.update { it.copy(error = R.string.profile_division_removed) }
    }

    private fun update(block: (CompetitionEditorState) -> CompetitionEditorState) {
        mutableState.update(block)
        val current = state.value
        saved["fixedGroup"] = current.fixedGroup
        saved["savedDivision"] = current.savedDivision
        saved["competitionInitialized"] = true; saved["competitionStep"] = current.step.ordinal
        saved["competitionName"] = current.name; saved["competitionYear"] =
            current.year; saved["competitionRank"] = current.rank
        saved["competitionUniform"] = current.uniform; saved["competitionBelt"] = current.belt
        saved["competitionWeight"] = current.weight; saved["competitionUnlimited"] =
            current.unlimited
        saved["competitionAbsolute"] = current.absolute; saved["competitionId"] =
            current.competitionId
        saved["competitionTouched"] = ArrayList(touched)
    }

    fun name(value: String) {
        if (state.value.fixedGroup || state.value.saving) return
        val previousYear = saved.remove<Int>("previousYear")
        saved.remove<Int>("linkedYear")
        update {
            it.copy(
                year = previousYear ?: it.year,
                name = value,
                competitionId = null,
                error = null,
                suggestions = emptyList(),
                searchFailed = false
            )
        }
        search?.cancel()
        if (value.isBlank()) return
        search = viewModelScope.launch {
            delay(300)
            val result = repository.searchCompetitions(value.trim())
            if (!kotlinx.coroutines.currentCoroutineContext().isActive || state.value.name != value || state.value.step != CompetitionStep.NAME) return@launch
            update {
                it.copy(suggestions = if (result is AppResult.Success) result.data.sortedByDescending { candidate ->
                    normalize(
                        candidate.name
                    ).startsWith(normalize(value))
                } else emptyList(), searchFailed = result is AppResult.Failure)
            }
        }
    }

    private fun normalize(value: String) = value.filterNot(Char::isWhitespace).lowercase()
    fun suggestion(value: CompetitionSuggestion) {
        if (state.value.step != CompetitionStep.NAME) return
        search?.cancel()
        val previous = saved.get<Int>("previousYear") ?: state.value.year
        saved["previousYear"] = previous.takeIf { value.year != null }
        saved["linkedYear"] = value.year
        update {
            it.copy(
                name = value.name,
                year = value.year ?: previous,
                competitionId = value.id,
                suggestions = emptyList(),
                searchFailed = false
            )
        }
    }

    fun year(value: Int) {
        if (!state.value.fixedGroup) update {
            it.copy(
                year = value,
                competitionId = if (saved.get<Int>("linkedYear")?.let { year -> year != value } == true) null else it.competitionId
            )
        }
    }

    fun rank(value: String) {
        update { it.copy(rank = value) }
    }

    fun uniform(value: String?) {
        touched += "uniform"; update { it.copy(uniform = value) }
    }

    fun belt(value: String?) {
        touched += "belt"; update { it.copy(belt = value) }
    }

    fun weight(value: String) {
        // 붙여넣은 '76kg' 등도 버리지 않고 숫자만 남겨 받는다(iOS).
        val sanitized = sanitizeWeightInput(value)
        if (sanitized == state.value.weight) return
        touched += "weight"; update { it.copy(weight = sanitized) }
    }

    fun unlimited(value: Boolean) {
        touched += "weight"; update {
            it.copy(
                unlimited = value,
                absolute = if (value) false else it.absolute
            )
        }
    }

    fun absolute(value: Boolean) {
        touched += "absolute"; touched += "weight"; update {
            it.copy(
                absolute = value,
                unlimited = if (value) false else it.unlimited
            )
        }
    }

    fun back(onClose: () -> Unit) {
        if (state.value.loading || state.value.saving) return
        when (state.value.step) {
            CompetitionStep.COMPLETE -> onClose()
            CompetitionStep.RESULT -> if (state.value.savedDivision) update {
                it.copy(step = CompetitionStep.COMPLETE, celebrate = false)
            } else onClose()
            CompetitionStep.NAME -> update { it.copy(step = CompetitionStep.RESULT) }
            CompetitionStep.YEAR -> update { it.copy(step = CompetitionStep.NAME) }
            CompetitionStep.DIVISION -> update { it.copy(step = if (it.fixedGroup) CompetitionStep.RESULT else CompetitionStep.YEAR) }
        }
    }

    fun next() {
        if (state.value.loading || state.value.saving) return
        when (state.value.step) {
            CompetitionStep.RESULT -> update { it.copy(step = if (it.fixedGroup) CompetitionStep.DIVISION else CompetitionStep.NAME) }
            CompetitionStep.NAME -> if (state.value.name.trim()
                    .isNotEmpty()
            ) update { it.copy(step = CompetitionStep.YEAR, error = null) }

            CompetitionStep.YEAR -> { saved.remove<Int>("previousYear"); update { it.copy(step = CompetitionStep.DIVISION) } }
            CompetitionStep.DIVISION -> save(false)
            CompetitionStep.COMPLETE -> Unit
        }
    }

    fun saveErrorShown() {
        mutableState.update { if (it.error == R.string.profile_save_error) it.copy(error = null) else it }
    }

    fun save(skip: Boolean) {
        val form = state.value
        if (form.editing || form.saving || form.name.isBlank() || form.error == R.string.profile_division_removed) return
        update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            var submitted: CompetitionInfo? = null
            // 저장소가 저장 직전에 프로필을 다시 조회한다. 입력 중 다른 곳에서 추가한 기록도 보존하도록 최신 목록에 더한다.
            val result = repository.updateCompetitions { current ->
                if (form.fixedGroup && form.completedEntries.isNotEmpty() &&
                    form.completedEntries.none { prior -> current.any { it.groupKey() == prior.groupKey() } }) null
                else {
                    val addition = entry(form, current, skip)
                    submitted = addition
                    current + addition
                }
            }
            val entry = submitted
            when (result) {
                is AppResult.Failure -> {
                    // 저장 시 조회나 쓰기가 실패해도 현재 단계와 입력값을 유지한다. 다시 저장하면 최신 목록부터 다시 조회한다.
                    analytics.recordErrorShown(result.error)
                    update {
                        it.copy(
                            saving = false,
                            error = R.string.profile_save_error
                        )
                    }
                }

                is AppResult.Success -> {
                    if (entry == null || result.data == null) {
                        update { it.copy(saving = false, error = R.string.profile_division_removed) }
                        return@launch
                    }
                    analytics.record("competition_record_save", buildMap {
                        put("from", analyticsEntry)
                        put("method", if (entry.competitionId == null) "typed" else "autocomplete")
                        entry.competitionRank?.let { put("medal", it.name.lowercase()) }
                        entry.competitionId?.let { put("competition_id", "comp_$it") }
                    })
                    // 대회 추가는 대회 기록 저장과 MY 항목 저장을 함께 남긴다(iOS).
                    analytics.recordProfileEdit("competition", "add")
                    // MY에서 등록 대회에 연결해 저장한 기록도 열린 웹의 '결과 남기기'를 바로 닫게 알린다(iOS).
                    (webCompetitionId ?: entry.competitionId)?.let { changes.competitionSaved(it) }
                    if (entry.weightBound != null) {
                        saved["recentWeight"] = entry.weightLimit
                        saved["recentOver"] = entry.weightBound == CompetitionWeightBound.OVER
                    }
                    update {
                        it.copy(
                            saving = false, step = CompetitionStep.COMPLETE, savedDivision = true, celebrate = true,
                            completedEntries = form.completedEntries + entry)
                    }
                }
            }
        }
    }

    private fun entry(form: CompetitionEditorState, current: List<CompetitionInfo>, skip: Boolean): CompetitionInfo {
        val under = form.weight.toDoubleOrNull()?.takeIf { it > 0 }
        val bound =
            if (form.absolute) null else if (form.unlimited) CompetitionWeightBound.OVER else if (under != null) CompetitionWeightBound.UNDER else null
        val group =
            current.firstOrNull { it.competitionYear == form.year && it.competitionName == form.name }
        return CompetitionInfo(
            competitionYear = form.year,
            competitionName = form.name.trim(),
            competitionRank = form.rank.toCompetitionRank(),
            uniform = if (skip && "uniform" !in touched) null else CompetitionUniform.entries.firstOrNull { it.name == form.uniform },
            belt = if (skip && "belt" !in touched) null else form.belt.toBeltRank(),
            weightBound = if (skip && "weight" !in touched) null else bound,
            weightLimit = if (skip && "weight" !in touched || form.absolute) null else if (bound == CompetitionWeightBound.OVER) original?.weightLimit?.takeIf { original?.weightBound == CompetitionWeightBound.OVER } else under,
            absolute = form.absolute && (!skip || "absolute" in touched),
            competitionId = form.competitionId,
            isPinned = original?.isPinned ?: group?.isPinned ?: false,
            displayOrder = original?.displayOrder ?: group?.displayOrder,
        )
    }

    /** Captures the form before navigation releases the destination's ViewModel. */
    fun editOperation(delete: Boolean): (suspend () -> Int)? {
        val form = state.value
        if (!form.editing || form.saving || original == null) return null
        update { it.copy(saving = true) }
        return operation@{
            val result = repository.updateCompetitions { latest ->
                val index = findOriginal(latest)
                if (index < 0) return@updateCompetitions null
                latest.toMutableList().apply {
                    if (delete) removeAt(index) else {
                        val existing = this[index]
                        this[index] = entry(form, latest, false).copy(isPinned = existing.isPinned, displayOrder = existing.displayOrder)
                    }
                }
            }
            val error = when (result) {
                is AppResult.Failure -> {
                    analytics.recordErrorShown(result.error)
                    if (delete) R.string.profile_delete_error else R.string.profile_save_error
                }
                is AppResult.Success -> if (result.data == null) R.string.profile_division_removed else {
                    analytics.recordProfileEdit("competition", if (delete) "delete" else "edit")
                    null
                }
            }
            if (error != null) update { it.copy(saving = false, error = error) }
            error ?: if (delete) R.string.profile_competition_deleted else R.string.profile_competition_updated
        }
    }

    private fun findOriginal(entries: List<CompetitionInfo>): Int {
        val target = original ?: return -1
        if (entries.getOrNull(originalIndex) == target) return originalIndex
        val exact = entries.indexOf(target)
        if (exact >= 0) return exact
        return entries.indexOfFirst { it.copy(isPinned = target.isPinned, displayOrder = target.displayOrder) == target }
    }

    fun anotherDivision() {
        touched.removeAll(setOf("weight", "absolute"))
        update {
            it.copy(
                step = CompetitionStep.RESULT,
                fixedGroup = true,
                absolute = false,
                weight = saved.get<Double>("recentWeight")?.let(::competitionWeightText).orEmpty(),
                unlimited = saved["recentOver"] ?: false,
                editing = false,
                rank = "GOLD",
                error = null
            )
        }
    }
}
