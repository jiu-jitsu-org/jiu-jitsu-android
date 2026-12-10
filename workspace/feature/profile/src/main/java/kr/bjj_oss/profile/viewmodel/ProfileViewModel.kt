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
    internal val analytics: AnalyticsRepository,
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

    private val suspensions = Channel<AccountSuspension>(Channel.BUFFERED)
    val suspensionEvents = suspensions.receiveAsFlow()

    private val messages = Channel<Int>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    private var refresh: Job? = null
    private var mutation: Job? = null
    private var profileRevision = 0L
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
        val revision = profileRevision
        refresh = viewModelScope.launch {
            mutableState.update { it.copy(loading = initial && it.community == null, refreshing = true, loadFailed = false) }
            // A failed source does not discard the other source's successful result.
            launch {
                val result = communityRepository.getCommunityProfile()
                if (generation == sessionGeneration && result is AppResult.Failure) {
                    mutableState.update { it.copy(loadFailed = true) }
                    if (initial) {
                        analytics.recordErrorShown(result.error)
                        messages.send(R.string.profile_load_error)
                    }
                }
            }
            launch {
                val result = userRepository.getUserProfileInfo()
                if (revision == profileRevision && generation == sessionGeneration && coroutineContext[Job]?.isActive == true && result is AppResult.Success) {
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
                    is AppResult.Failure -> {
                        analytics.recordErrorShown(result.error)
                        messages.send(R.string.profile_save_error)
                    }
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
        save(CommunityProfileUpdate(CommunityProfileField.BACKGROUND_PATTERN, backgroundPattern = pattern)) {
            analytics.recordProfileEdit("header_pattern", "edit")
        }
    }

    fun changeBelt(rank: BELT_RANK, stripe: BELT_STRIPE) {
        val profile = state.value.community ?: return
        if (profile.beltRank == rank && profile.beltStripe == stripe) return
        save(CommunityProfileUpdate(CommunityProfileField.BELT, beltRank = rank, beltStripe = stripe)) { saved ->
            analytics.recordProfileEdit("belt", if (profile.beltRank == null) "add" else "edit")
            analytics.recordBeltUpdate(profile.beltRank, profile.beltStripe, saved.beltRank, saved.beltStripe, "my_profile")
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

    /** [action]: 저장에 성공했을 때 남길 profile_edit(competition) 종류. 고정 해제처럼 사전에 없는 것은 null. */
    private fun changeCompetitions(success: Int?, action: String?, transform: (List<CompetitionInfo>) -> List<CompetitionInfo>?) {
        if (state.value.busy || state.value.isGuest) return
        refresh?.cancel()
        mutation = viewModelScope.launch {
            mutableState.update { it.copy(saving = true) }
            try {
                val message = when (val result = communityRepository.updateCompetitions(transform)) {
                    is AppResult.Failure -> {
                        analytics.recordErrorShown(result.error)
                        R.string.profile_save_error
                    }
                    is AppResult.Success -> if (result.data == null) R.string.profile_division_removed else {
                        action?.let { analytics.recordProfileEdit("competition", it) }
                        success
                    }
                }
                message?.let { messages.send(it) }
            } finally {
                mutableState.update { it.copy(saving = false, orderDraft = null) }
            }
        }
    }

    fun deleteGroup(group: CompetitionGroup) {
        changeCompetitions(R.string.profile_competition_deleted, "delete") { entries ->
            group.matchIndices(entries)?.let { indices -> entries.filterIndexed { i, _ -> i !in indices } }
        }
    }

    fun togglePin(group: CompetitionGroup) {
        val pin = !group.pinned
        if (pin && state.value.community?.competitions.orEmpty().competitionGroups().count { it.pinned } >= 3) {
            messages.trySend(R.string.profile_pin_limit)
            return
        }
        changeCompetitions(if (pin) R.string.profile_pinned else R.string.profile_unpinned, "pin".takeIf { pin }) { entries ->
            val indices = group.matchIndices(entries) ?: return@changeCompetitions null
            val others = entries.competitionGroups().filter { it.pinned && it.key != group.key }
            if (pin && others.size >= 3) {
                messages.trySend(R.string.profile_pin_limit)
                return@changeCompetitions null
            }
            val orders = others.mapIndexed { index, other -> other.key to index + (if (pin) 1 else 0) }.toMap()
            entries.mapIndexed { index, entry ->
                when {
                    index in indices -> entry.copy(isPinned = pin, displayOrder = if (pin) 0 else null)
                    entry.groupKey() in orders -> entry.copy(displayOrder = orders[entry.groupKey()])
                    else -> entry
                }
            }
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
        changeCompetitions(null, "reorder") { latest ->
            val fresh = latest.competitionGroups()
            if (groups.any { it.matchIndices(latest) == null } || fresh.any { group ->
                    groups.any { it.key == group.key && it.pinned != group.pinned }
                }) return@changeCompetitions null
            val keys = draft + fresh.map { it.key }.filterNot { it in draft }
            latest.inGroupOrder(keys, changed)
        }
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

    fun uploadImage(uri: String, verification: Boolean, method: String? = null) {
        if (state.value.busy || state.value.isGuest || state.value.user == null) return
        if (verification) profileRevision++
        refresh?.cancel()
        val generation = sessionGeneration
        val hadImage = state.value.user?.profileImageUrl != null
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
                            if (verification) user.copy(ownerVerification = OwnerVerification(VerificationStatus.PENDING, image.imageUrl, requestedAt = java.time.Instant.now().toString()))
                            else user.copy(profileImageUrl = image.imageUrl, profileImageFileId = image.id)
                        }) }
                        if (verification) analytics.recordProfileEdit("owner_cert", "add", method)
                        else analytics.recordProfileEdit("photo", if (hadImage) "edit" else "add", method)
                        if (!verification) sessionRepository.updateCachedProfile(state.value.nickname, image.imageUrl)
                        messages.send(if (verification) R.string.profile_verification_sent else R.string.profile_image_updated)
                    }
                    is AppResult.Failure -> {
                        analytics.recordErrorShown(result.error, ErrorShownType.UPLOAD)
                        val suspension = result.error.accountSuspension
                        if (!verification && suspension != null) {
                            suspensions.send(suspension)
                        } else {
                            val message = if (result.error.serverCode == "IMAGE_LINK") {
                                if (verification) R.string.profile_verification_error else R.string.profile_image_save_error
                            } else if (verification) R.string.cert_upload_error else R.string.profile_image_upload_error
                            messages.send(message)
                        }
                    }
                    null -> {
                        analytics.recordErrorShown(ErrorShownType.UPLOAD)
                        messages.send(if (verification) R.string.cert_upload_error else R.string.profile_image_upload_error)
                    }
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
        val id = user.profileImageFileId ?: run { viewModelScope.launch { messages.send(R.string.profile_image_delete_unavailable) }; return }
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
                        analytics.recordProfileEdit("photo", "delete")
                        messages.send(R.string.profile_image_deleted)
                    }
                    is AppResult.Failure -> {
                        analytics.recordErrorShown(result.error)
                        val suspension = result.error.accountSuspension
                        if (suspension == null) messages.send(R.string.profile_image_save_error)
                        else suspensions.send(suspension)
                    }
                }
            } finally {
                if (generation == sessionGeneration) mutableState.update { it.copy(imageOperation = null) }
            }
        }
    }
}
