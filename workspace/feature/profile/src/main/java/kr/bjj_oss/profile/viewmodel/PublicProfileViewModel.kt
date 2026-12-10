package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.*
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R

data class PublicProfileState(
    val author: PublicProfile? = null,
    val viewerId: Int? = null,
    val failed: Boolean = false,
    val missing: Boolean = false,
    val busy: Boolean = false,
    val promptBelt: Boolean = false,
    /** 벨트 묻기 시트에서 저장이 실패함 — 부제 자리에 다시 누르라는 안내(iOS BeltPromptView). 다시 저장하면 지운다. */
    val beltFailed: Boolean = false,
    /** 신고가 끝난 뒤 차단을 한 번 묻는 중(iOS blockAfterReport). */
    val offerBlock: Boolean = false,
) {
    val canModerate get() = author != null && viewerId != null && author.userId != viewerId
}

@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val profiles: PublicProfileRepository,
    private val community: CommunityRepository,
    private val users: UserRepository,
    private val sessions: SessionRepository,
    private val hints: ProfileHintRepository,
    private val analytics: AnalyticsRepository,
) : ViewModel() {
    val hasOpenedFavorites = hints.hasOpenedFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun recordFavoritesOpened() {
        viewModelScope.launch { hints.recordFavoritesOpened() }
    }

    private val id = requireNotNull(saved.get<Int>("userId"))
    private val attempt = MutableStateFlow(0)
    private val mutableState = MutableStateFlow(PublicProfileState())
    val state = mutableState.asStateFlow()
    private val messages = Channel<Int>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    private var mutation: Job? = null

    init {
        viewModelScope.launch {
            combine(sessions.revision, attempt) { revision, retry -> revision to retry }.collectLatest {
                mutation?.cancelAndJoin()
                mutableState.value = PublicProfileState()
                coroutineScope {
                    val member = sessions.isLoggedIn()
                    if (member) launch {
                        val viewer = users.getUserProfileInfo()
                        if (viewer is AppResult.Success) mutableState.update { it.copy(viewerId = viewer.data.id?.takeIf { id -> id > 0 }) }
                    }
                    when (val response = profiles.get(id)) {
                        is AppResult.Failure -> {
                            val missing = response.error.serverCode == "U0011"
                            analytics.recordErrorShown(response.error, ErrorShownType.NOT_FOUND.takeIf { missing })
                            mutableState.update { it.copy(failed = !missing, missing = missing) }
                        }
                        is AppResult.Success -> {
                            mutableState.update { it.copy(author = response.data) }
                            if (member && hints.claimBeltCheck()) {
                                val own = community.getCommunityProfile()
                                if (own is AppResult.Success && own.data.beltRank == null) {
                                    mutableState.update { it.copy(promptBelt = true) }
                                    recordBeltPrompt("view")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun retry() {
        if (state.value.failed) attempt.update { it + 1 }
    }

    fun dismissBelt() {
        if (state.value.busy || !state.value.promptBelt) return
        mutableState.update { it.copy(promptBelt = false) }
        recordBeltPrompt("later")
        viewModelScope.launch { hints.snoozeBeltPrompt() }
    }

    fun saveBelt(rank: BELT_RANK, stripe: BELT_STRIPE) {
        if (!state.value.promptBelt || state.value.busy) return
        mutableState.update { it.copy(beltFailed = false) }
        mutate {
            val result = community.modifyCommunityProfile(CommunityProfileUpdate(CommunityProfileField.BELT,
                beltRank = rank, beltStripe = stripe))
            when (result) {
                is AppResult.Success -> {
                    mutableState.update { it.copy(promptBelt = false) }
                    messages.send(R.string.public_profile_belt_saved)
                    recordBeltPrompt("save")
                    // 띠가 없는 회원에게만 뜨므로 저장 전 띠는 없다(first_set).
                    analytics.recordBeltUpdate(null, null, result.data.beltRank, result.data.beltStripe, "belt_prompt")
                }
                is AppResult.Failure -> {
                    // 시트를 닫지 않고 다시 누를 수 있게 둔다.
                    analytics.recordErrorShown(result.error)
                    mutableState.update { it.copy(beltFailed = true) }
                }
            }
        }
    }

    fun report(reason: String, detail: String?) {
        if (!state.value.canModerate) return
        mutate {
            val result = profiles.report(id, reason, detail)
            // 이미 신고한 회원(U0008)도 신고를 낸 것으로 센다(iOS · 사전 "이미 신고한 것 포함").
            if (result is AppResult.Success || (result as? AppResult.Failure)?.error?.serverCode == ALREADY_REPORTED) {
                analytics.record("report_submit", buildMap {
                    put("content_type", "user")
                    reason.lowercase().takeIf { it in REPORT_REASONS }?.let { put("reason", it) }
                    put("from", "user_profile")
                })
            } else if (result is AppResult.Failure) analytics.recordErrorShown(result.error)
            when (val outcome = reportOutcome(result, state.value.author?.isBlocked)) {
                ReportOutcome.OfferBlock -> mutableState.update { it.copy(offerBlock = true) }
                is ReportOutcome.Notice -> messages.send(outcome.message)
            }
        }
    }

    /** 신고 뒤 확인창의 [차단]. 차단 요청은 ⋯ → 차단하기와 같고 안내만 다르다. */
    fun blockAfterReport() {
        if (!state.value.offerBlock || state.value.busy) return
        mutableState.update { it.copy(offerBlock = false) }
        setBlocked(true, afterReport = true)
    }

    /** 신고 뒤 확인창의 [괜찮아요] · 바깥 누름 — 신고는 이미 됐으므로 따로 안내하지 않는다. */
    fun dismissBlockOffer() {
        mutableState.update { it.copy(offerBlock = false) }
    }

    fun setBlocked(blocked: Boolean, afterReport: Boolean = false) {
        if (!state.value.canModerate || state.value.author?.isBlocked != !blocked) return
        mutate {
            val result = profiles.setBlocked(id, blocked)
            when (result) {
                is AppResult.Success -> {
                    mutableState.update { it.copy(author = it.author?.copy(isBlocked = result.data)) }
                    // 서버 차단은 토글이라 결과가 요청과 다를 수 있다 — 요청한 상태가 된 때만 센다.
                    if (result.data == blocked) analytics.record("user_block", mapOf("state" to if (blocked) "on" else "off", "from" to "user_profile"))
                }
                is AppResult.Failure -> analytics.recordErrorShown(result.error)
            }
            messages.send(blockMessage(result, blocked, afterReport))
        }
    }

    private fun recordBeltPrompt(action: String) =
        analytics.record("belt_prompt", mapOf("action" to action, "from" to "user_profile"))

    private fun mutate(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true) }
        mutation = viewModelScope.launch {
            try { if (sessions.isLoggedIn()) action() }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }
}

/** 신고 사유(사전 `reason`). 서버 사유 코드의 소문자, 모르는 값은 싣지 않는다(iOS ReportReason). */
private val REPORT_REASONS = setOf(
    "spam", "abuse", "adult", "harassment", "incitement", "rights_violation", "illegal_filming", "other",
)
