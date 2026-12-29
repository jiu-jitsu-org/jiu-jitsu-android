package kr.bjj_oss.setting.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kr.bjj_oss.data.repository.recordErrorShown
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.NoticeSettingInfo
import kr.bjj_oss.setting.R

internal enum class Category(val title: Int, val hint: Int, val analyticsSection: String) {
    Security(R.string.settings_security, R.string.settings_security_hint, "security"),
    Service(R.string.settings_service, R.string.settings_service_hint, "service"),
    Community(R.string.settings_community, R.string.settings_community_hint, "community"),
    BalanceResult(R.string.settings_balance_result, R.string.settings_balance_result_hint, "balance_result"),
    Competition(R.string.settings_competition, R.string.settings_competition_hint, "competition"),
    Marketing(R.string.settings_marketing, R.string.settings_marketing_hint, "marketing");

    fun read(s: NoticeSettingInfo) = when (this) {
        Security -> s.securityEnabled
        Service -> s.serviceEnabled
        Community -> s.communityEnabled
        BalanceResult -> s.balanceResultEnabled
        Competition -> s.competitionEnabled
        Marketing -> s.marketingEnabled
    }
    fun write(s: NoticeSettingInfo, value: Boolean) = when (this) {
        Security -> s.copy(securityEnabled = value)
        Service -> s.copy(serviceEnabled = value)
        Community -> s.copy(communityEnabled = value)
        BalanceResult -> s.copy(balanceResultEnabled = value)
        Competition -> s.copy(competitionEnabled = value)
        Marketing -> s.copy(marketingEnabled = value)
    }
}

internal sealed interface NoticeEffect {
    data class SaveFailed(val error: AppError, val screenOpen: Boolean) : NoticeEffect
    data object CompetitionEnabled : NoticeEffect
}

/** Scoped above the navigation entries so a submitted write can finish after both screens close. */
@HiltViewModel
class NotificationViewModel @Inject constructor(
    private val notices: NoticeRepository,
    private val sessions: SessionRepository,
    private val analytics: AnalyticsRepository,
    private val device: kr.bjj_oss.data.repository.PushTokenClient,
) : ViewModel() {
    internal fun canDisplay() = device.canDisplayNotifications()

    /** 설정 › 알림에서 물은 기기 알림 권한의 답(`push_permission_result`, iOS settings_device · settings_competition). */
    internal fun recordPermissionResult(granted: Boolean, enabled: Boolean, competition: Boolean) {
        analytics.setUserProperty("push_enabled", enabled.toString())
        analytics.record("push_permission_result", mapOf(
            "result" to if (granted) "granted" else "denied",
            "trigger" to if (competition) "settings_competition" else "settings_device",
        ))
    }

    /** 관심 대회 알림을 켜려는데 기기 알림이 꺼져 있어 띄운 안내에서 고른 것(`push_settings_prompt`). */
    internal fun recordSettingsPrompt(openSettings: Boolean) = analytics.record("push_settings_prompt", mapOf(
        "action" to if (openSettings) "open_settings" else "later",
        "trigger" to "settings_competition",
    ))

    private val draft = MutableStateFlow<NoticeSettingInfo?>(null)
    internal val setting = draft.asStateFlow()
    private val fetchError = MutableStateFlow(false)
    internal val failed = fetchError.asStateFlow()
    private val events = Channel<NoticeEffect>(Channel.UNLIMITED)
    internal val effects = events.receiveAsFlow()
    private var saved: NoticeSettingInfo? = null
    private val edits = mutableMapOf<Category, Boolean>()
    private var sent: Map<Category, Boolean> = emptyMap()
    private var generation = 0L
    private var read: Job? = null
    private var debounce: Job? = null
    private var write: Job? = null
    private var open = false
    private var revision: Long? = null

    init {
        viewModelScope.launch {
            sessions.revision.collect { next ->
                if (revision != next) {
                    revision = next
                    read?.cancel()
                    write?.cancel()
                    debounce?.cancel()
                    generation++
                    edits.clear()
                    sent = emptyMap()
                    saved = null
                    draft.value = null
                    fetchError.value = false
                    if (open) refresh()
                }
            }
        }
        viewModelScope.launch { notices.settingChanges.collect { if (open) refresh() } }
    }

    internal fun enter() {
        open = true
        if (sent.isEmpty() && edits.isEmpty()) {
            saved = null
            draft.value = null
        }
        refresh()
    }

    internal fun leave() {
        open = false
        read?.cancel()
        debounce?.cancel()
        save()
    }

    internal fun refreshIfNeeded() {
        if (open && draft.value == null && read?.isActive != true) refresh()
    }

    internal fun refresh() {
        val epoch = revision ?: return
        read?.cancel()
        val start = generation
        fetchError.value = false
        read = viewModelScope.launch {
            if (!sessions.isLoggedIn() || sessions.revision.first() != epoch) return@launch
            when (val result = notices.fetchNoticeSetting()) {
                is AppResult.Success -> {
                    if (start != generation || sessions.revision.first() != epoch) return@launch
                    val current = draft.value
                    if (current == null || (edits.isEmpty() && sent.isEmpty())) {
                        saved = result.data
                        draft.value = result.data
                    } else {
                        // 다른 기기에서 변경할 수 있는 두 설정을 각각 동기화한다.
                        // 편집 중이거나 저장 응답을 기다리는 항목은 로컬 입력을 유지한다.
                        var updated: NoticeSettingInfo = current
                        for (category in listOf(Category.BalanceResult, Category.Competition)) {
                            if (category in edits || category in sent) continue
                            val remote = category.read(result.data)
                            saved = saved?.let { category.write(it, remote) }
                            updated = category.write(updated, remote)
                        }
                        draft.value = updated
                    }
                }
                is AppResult.Failure -> {
                    if (draft.value == null) analytics.recordErrorShown(result.error)
                    fetchError.value = draft.value == null
                }
            }
        }
    }

    internal fun change(category: Category, value: Boolean) {
        val current = draft.value ?: return
        if (category.read(current) == value) return
        edits[category] = value
        draft.value = category.write(current, value)
        generation++
        debounce?.cancel()
        debounce = viewModelScope.launch { delay(300); save() }
    }

    private fun save() {
        if (sent.isNotEmpty() || edits.isEmpty()) return
        val epoch = revision ?: return
        val baseline = saved ?: return
        val desired = draft.value ?: return
        sent = edits.filter { (category, value) -> category.read(baseline) != value }
        edits.clear()
        if (sent.isEmpty()) return
        val includeCompetition = Category.Competition in sent
        write = viewModelScope.launch {
            if (sessions.revision.first() != epoch || !sessions.isLoggedIn()) return@launch
            val result = notices.updateNoticeSetting(
                setting = desired,
                includeCompetition = includeCompetition,
                includeBalanceResult = Category.BalanceResult in sent,
                sessionRevision = epoch,
            )
            if (sessions.revision.first() != epoch) return@launch
            generation++
            when (result) {
                is AppResult.Success -> {
                    saved = result.data
                    for (category in sent.keys) {
                        val after = category.read(result.data)
                        if (category.read(baseline) != after) analytics.record("notification_setting_change",
                            mapOf("section" to category.analyticsSection, "state" to if (after) "on" else "off"))
                    }
                    if (includeCompetition && desired.competitionEnabled && result.data.competitionEnabled)
                        events.trySend(NoticeEffect.CompetitionEnabled)
                }
                is AppResult.Failure -> {
                    analytics.recordErrorShown(result.error)
                    // leave()도 대기 중인 변경을 저장하므로 요청을 시작한 뒤에 화면이 닫힐 수 있다.
                    // 응답 시점의 화면 상태를 오류와 함께 보내 호스트가 알맞은 안내를 고르게 한다.
                    events.trySend(NoticeEffect.SaveFailed(result.error, screenOpen = open))
                }
            }
            // Preserve input made during this request, including a change back to the old value.
            draft.value = edits.entries.fold(requireNotNull(saved)) { state, (field, value) -> field.write(state, value) }
            sent = emptyMap()
            if (result is AppResult.Failure) refresh()
            if (!open || debounce?.isActive != true) save()
        }
    }
}
