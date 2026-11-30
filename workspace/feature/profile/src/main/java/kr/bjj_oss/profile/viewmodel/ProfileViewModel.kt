package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.data.repository.*
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.BuildConfig
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val communityRepository: CommunityRepository,
    private val userRepository: UserRepository,
    private val sessionRepository: SessionRepository,
    private val imageRepository: ImageRepository,
    private val profileHints: ProfileHintRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileUiState())
    val state = mutableState.asStateFlow()
    // 저장값을 읽기 전에는 이미 열어본 것으로 취급해 재방문 시 힌트가 잠깐 재생되는 것을 막는다.
    val hasOpenedFavorites = profileHints.hasOpenedFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun recordFavoritesOpened() {
        viewModelScope.launch { profileHints.recordFavoritesOpened() }
    }

    private val messages = Channel<Int>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    private var refresh: Job? = null
    private var mutation: Job? = null
    private var sessionGeneration = 0L

    init {
        viewModelScope.launch {
            communityRepository.communityProfile.collect { profile ->
                mutableState.update { old ->
                    val groups = profile?.competitions.orEmpty().competitionGroups()
                    val keys = groups.map { it.key }
                    val draft = old.orderDraft?.let { draft ->
                        // Reconcile latest rows while preserving draft order within each pin boundary.
                        groups.groupBy { it.pinned }.entries.sortedByDescending { it.key }.flatMap { (_, rows) ->
                            val available = rows.map { it.key }
                            draft.filter { it in available } + available.filterNot { it in draft }
                        }
                    }?.takeIf { keys.isNotEmpty() }
                    old.copy(community = profile, orderDraft = draft)
                }
            }
        }
        viewModelScope.launch { sessionRepository.nickname.collect { name -> mutableState.update { it.copy(sessionNickname = name.orEmpty()) } } }
        viewModelScope.launch {
            sessionRepository.revision.collect {
                sessionGeneration++
                refresh?.cancel(); mutation?.cancel()
                val loggedIn = sessionRepository.isLoggedIn()
                mutableState.value = ProfileUiState(avatarSession = sessionGeneration, isGuest = !loggedIn, sessionReady = true,
                    sessionNickname = sessionRepository.nickname.first().orEmpty(),
                    community = if (loggedIn) communityRepository.communityProfile.value else null)
                if (loggedIn) refresh(initial = true)
            }
        }
    }

    fun refresh(initial: Boolean = false) {
        val old = state.value
        if (!old.sessionReady || old.isGuest || old.busy || refresh?.isActive == true) return
        val generation = sessionGeneration
        refresh = viewModelScope.launch {
            mutableState.update { it.copy(loading = initial && it.community == null, refreshing = true, loadFailed = false) }
            // A failed source does not discard the other source's successful result.
            launch {
                val result = communityRepository.getCommunityProfile()
                if (generation == sessionGeneration && result is AppResult.Failure) {
                    mutableState.update { it.copy(loadFailed = true) }
                    if (initial) messages.send(R.string.profile_load_error)
                }
            }
            launch {
                val result = userRepository.getUserProfileInfo()
                if (generation == sessionGeneration && coroutineContext[Job]?.isActive == true && result is AppResult.Success) {
                    mutableState.update { it.copy(user = result.data, avatarPreview = null) }
                }
            }
        }.also { job -> job.invokeOnCompletion {
            if (generation == sessionGeneration) mutableState.update { it.copy(loading = false, refreshing = false) }
        } }
    }

    private fun save(
        update: CommunityProfileUpdate,
        onSaved: suspend (CommunityProfileInfo) -> Unit = {},
    ) {
        if (state.value.busy || state.value.isGuest || state.value.community == null) return
        refresh?.cancel()
        val generation = sessionGeneration
        mutation = viewModelScope.launch {
            mutableState.update { it.copy(saving = true, pendingHeaderPattern = update.backgroundPattern) }
            try {
                val result = communityRepository.modifyCommunityProfile(update)
                if (generation != sessionGeneration) return@launch
                when (result) {
                    is AppResult.Success -> onSaved(result.data)
                    is AppResult.Failure -> messages.send(R.string.profile_save_error)
                }
            } finally {
                if (generation == sessionGeneration) mutableState.update {
                    it.copy(
                        saving = false,
                        pendingHeaderPattern = null,
                        community = if (update.backgroundPattern != null) communityRepository.communityProfile.value else it.community,
                        orderDraft = if (update.backgroundPattern == null) null else it.orderDraft,
                    )
                }
            }
        }
    }

    fun changeHeaderPattern(pattern: String) {
        val current = state.value
        if (current.busy || current.isGuest) return
        val profile = current.community
        if (profile == null) {
            messages.trySend(R.string.profile_load_error)
            return
        }
        if (profile.beltRank == null || profile.backgroundPattern == pattern) return
        save(CommunityProfileUpdate(CommunityProfileField.BACKGROUND_PATTERN, backgroundPattern = pattern))
    }

    fun changeBelt(rank: BELT_RANK, stripe: BELT_STRIPE) {
        val profile = state.value.community ?: return
        if (profile.beltRank == rank && profile.beltStripe == stripe) return
        save(CommunityProfileUpdate(CommunityProfileField.BELT, beltRank = rank, beltStripe = stripe)) { saved ->
            val promotion = BeltPromotion.from(profile, saved)
            if (promotion != null) {
                mutableState.update { it.copy(beltPromotion = promotion) }
            } else {
                messages.send(if (profile.beltRank == null) R.string.profile_belt_created else R.string.profile_belt_updated)
            }
        }
    }

    fun dismissBeltPromotion() {
        mutableState.update { it.copy(beltPromotion = null, promotionDismissals = it.promotionDismissals + 1) }
    }

    fun deleteGroup(key: String) {
        if (state.value.orderDraft != null) return
        val entries = state.value.community?.competitions.orEmpty()
        val remaining = entries.filterNot { it.groupKey() == key }
        if (remaining.size == entries.size) return
        save(CommunityProfileUpdate(CommunityProfileField.COMPETITION, competitions = remaining)) {
            messages.send(R.string.profile_competition_deleted)
        }
    }

    fun togglePin(key: String) {
        if (state.value.busy || state.value.orderDraft != null) return
        val entries = state.value.community?.competitions.orEmpty()
        val groups = entries.competitionGroups()
        val target = groups.firstOrNull { it.key == key } ?: return
        if (!target.pinned && groups.count { it.pinned } >= 3) {
            viewModelScope.launch { messages.send(R.string.profile_pin_limit) }; return
        }
        val pinned = listOf(key) + groups.filter { it.pinned && it.key != key }.map { it.key }
        val updated = entries.map { entry ->
            val entryKey = entry.groupKey()
            when {
                entryKey == key -> entry.copy(isPinned = !target.pinned, displayOrder = if (target.pinned) null else 0)
                entryKey in pinned -> entry.copy(isPinned = true, displayOrder = pinned.indexOf(entryKey) - if (target.pinned) 1 else 0)
                else -> entry
            }
        }
        save(CommunityProfileUpdate(CommunityProfileField.COMPETITION, competitions = updated)) {
            messages.send(if (target.pinned) R.string.profile_unpinned else R.string.profile_pinned)
        }
    }

    fun moveGroup(key: String, direction: Int) {
        if (state.value.busy) return
        val groups = state.value.community?.competitions.orEmpty().competitionGroups()
        val keys = (state.value.orderDraft ?: groups.map { it.key }).toMutableList()
        val from = keys.indexOf(key); val to = from + direction
        if (from < 0 || to !in keys.indices) return
        val byKey = groups.associateBy { it.key }
        if (byKey[key]?.pinned != byKey[keys[to]]?.pinned) return
        keys.add(to, keys.removeAt(from))
        mutableState.update { it.copy(orderDraft = keys) }
    }
    fun beginOrder() {
        if (!state.value.busy) mutableState.update { it.copy(orderDraft = it.community?.competitions.orEmpty().competitionGroups().map { group -> group.key }) }
    }
    fun cancelOrder() { mutableState.update { it.copy(orderDraft = null) } }
    fun saveOrder() {
        val entries = state.value.community?.competitions.orEmpty()
        val draft = state.value.orderDraft ?: return
        val groups = entries.competitionGroups()
        val changed = setOf(true, false).filter { pin ->
            draft.filter { key -> groups.any { it.key == key && it.pinned == pin } } != groups.filter { it.pinned == pin }.map { it.key }
        }.toSet()
        if (changed.isEmpty()) { cancelOrder(); return }
        save(CommunityProfileUpdate(CommunityProfileField.COMPETITION, competitions = entries.inGroupOrder(draft, changed)))
    }

    suspend fun loadAvatarEditorProfile(): Boolean {
        val generation = sessionGeneration
        if (state.value.user == null) {
            refresh()
            refresh?.join()
        }
        return generation == sessionGeneration && !state.value.isGuest && state.value.user != null
    }

    fun avatarDisplayed(url: String, fileId: Long?, preview: String) {
        mutableState.update { current ->
            if (current.avatarPreview == preview && current.imageOperation == null &&
                current.user?.profileImageUrl == url && current.user.profileImageFileId == fileId
            ) current.copy(avatarPreview = null) else current
        }
    }

    fun uploadImage(uri: String, verification: Boolean) {
        if (state.value.busy || state.value.isGuest || state.value.user == null) return
        refresh?.cancel()
        val generation = sessionGeneration
        mutation = viewModelScope.launch {
            mutableState.update { it.copy(
                avatarPreview = if (verification) it.avatarPreview else uri,
                imageOperation = if (verification) ImageOperation.VERIFICATION else ImageOperation.UPLOAD,
            ) }
            var linked = false
            try {
                val result = if (BuildConfig.IMAGE_PUBLIC_KEY.isBlank()) null else if (verification)
                    imageRepository.uploadVerificationImage(uri, BuildConfig.IMAGE_PUBLIC_KEY)
                else imageRepository.uploadCommunityImage(uri, BuildConfig.IMAGE_PUBLIC_KEY)
                if (generation != sessionGeneration) return@launch
                when (result) {
                    is AppResult.Success -> {
                        linked = true
                        val image = result.data
                        mutableState.update { old -> old.copy(user = old.user?.let { user ->
                            if (verification) user.copy(ownerVerification = OwnerVerification(VerificationStatus.PENDING, image.imageUrl))
                            else user.copy(profileImageUrl = image.imageUrl, profileImageFileId = image.id)
                        }) }
                        if (!verification) sessionRepository.updateCachedProfile(state.value.nickname, image.imageUrl)
                        messages.send(if (verification) R.string.profile_verification_sent else R.string.profile_image_updated)
                    }
                    else -> messages.send(if (result is AppResult.Failure && result.error.serverCode == "IMAGE_LINK") {
                        if (verification) R.string.profile_verification_error else R.string.profile_image_save_error
                    } else R.string.profile_image_upload_error)
                }
            } finally {
                if (generation == sessionGeneration) mutableState.update { it.copy(
                    imageOperation = null,
                    avatarPreview = if (linked || verification) it.avatarPreview else null,
                ) }
            }
        }
    }

    fun deleteImage() {
        val user = state.value.user ?: return
        val id = user.profileImageFileId ?: run { viewModelScope.launch { messages.send(R.string.profile_image_unavailable) }; return }
        if (state.value.busy || state.value.isGuest) return
        refresh?.cancel()
        val generation = sessionGeneration
        mutation = viewModelScope.launch {
            mutableState.update { it.copy(imageOperation = ImageOperation.DELETE) }
            try {
                val result = imageRepository.deleteProfileImage(id)
                if (generation != sessionGeneration) return@launch
                when (result) {
                    is AppResult.Success -> {
                        mutableState.update { it.copy(avatarPreview = null, user = user.copy(profileImageUrl = null, profileImageFileId = null)) }
                        sessionRepository.updateCachedProfile(state.value.nickname, null)
                        messages.send(R.string.profile_image_deleted)
                    }
                    is AppResult.Failure -> messages.send(R.string.profile_image_save_error)
                }
            } finally {
                if (generation == sessionGeneration) mutableState.update { it.copy(imageOperation = null) }
            }
        }
    }
}
