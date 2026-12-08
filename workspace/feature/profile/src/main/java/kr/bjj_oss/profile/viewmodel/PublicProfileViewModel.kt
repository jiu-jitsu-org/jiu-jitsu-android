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
                        is AppResult.Failure -> mutableState.update {
                            val missing = response.error.serverCode == "U0011"
                            it.copy(failed = !missing, missing = missing)
                        }
                        is AppResult.Success -> {
                            mutableState.update { it.copy(author = response.data) }
                            if (member && hints.claimBeltCheck()) {
                                val own = community.getCommunityProfile()
                                if (own is AppResult.Success && own.data.beltRank == null) {
                                    mutableState.update { it.copy(promptBelt = true) }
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
        viewModelScope.launch { hints.snoozeBeltPrompt() }
    }

    fun saveBelt(rank: BELT_RANK, stripe: BELT_STRIPE) {
        if (!state.value.promptBelt) return
        mutate {
            val result = community.modifyCommunityProfile(CommunityProfileUpdate(CommunityProfileField.BELT,
                beltRank = rank, beltStripe = stripe))
            if (result is AppResult.Success) mutableState.update { it.copy(promptBelt = false) }
            else messages.send(R.string.profile_save_error)
        }
    }

    fun report(reason: String, detail: String?) {
        if (!state.value.canModerate) return
        mutate {
            val result = profiles.report(id, reason, detail)
            messages.send(if (result is AppResult.Success) R.string.public_profile_reported else R.string.public_profile_action_failed)
        }
    }

    fun setBlocked(blocked: Boolean) {
        if (!state.value.canModerate || state.value.author?.isBlocked != !blocked) return
        mutate {
            when (val result = profiles.setBlocked(id, blocked)) {
                is AppResult.Success -> mutableState.update { it.copy(author = it.author?.copy(isBlocked = result.data)) }
                is AppResult.Failure -> messages.send(R.string.public_profile_action_failed)
            }
        }
    }

    private fun mutate(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true) }
        mutation = viewModelScope.launch {
            try { if (sessions.isLoggedIn()) action() }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }
}
