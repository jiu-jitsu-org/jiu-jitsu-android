package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.ProfileChanges
import kr.bjj_oss.model.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModifyCompetitionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private val seoul = CompetitionSuggestion(id = 7, name = "서울 오픈", year = 2024)

    @Test fun savingSuggestionFromMyProfileNotifiesThatCompetition() = runTest(dispatcher) {
        val repository = FakeCommunityRepository(suggestions = listOf(seoul))
        val (model, received) = start(repository)
        model.initialize(-1, null, null, null, null)
        model.next()
        model.name("서울")
        advanceUntilIdle()
        assertEquals(listOf(seoul), model.state.value.suggestions)
        model.suggestion(seoul)
        assertEquals(2024, model.state.value.year)
        repeat(3) { model.next() }
        advanceUntilIdle()

        assertEquals(CompetitionStep.COMPLETE, model.state.value.step)
        assertEquals(7, repository.saved.last().competitionId)
        assertEquals(listOf<ProfileChange>(ProfileChange.CompetitionSaved(7)), received)
    }

    @Test fun typedNameSavesWithoutCompetitionNotice() = runTest(dispatcher) {
        val repository = FakeCommunityRepository(suggestions = listOf(seoul))
        val (model, received) = start(repository)
        model.initialize(-1, null, null, null, null)
        model.next()
        model.name("동네 오픈")
        advanceUntilIdle()
        repeat(3) { model.next() }
        advanceUntilIdle()

        assertNull(repository.saved.last().competitionId)
        assertTrue(received.isEmpty())
    }

    @Test fun editingNameAfterSuggestionUnlinksTheRecord() = runTest(dispatcher) {
        val repository = FakeCommunityRepository(suggestions = listOf(seoul))
        val (model, received) = start(repository)
        model.initialize(-1, null, null, null, null)
        model.next()
        model.name("서울")
        advanceUntilIdle()
        model.suggestion(seoul)
        model.name("서울 오픈 2부")
        advanceUntilIdle()
        repeat(3) { model.next() }
        advanceUntilIdle()

        assertNull(repository.saved.last().competitionId)
        assertTrue(received.isEmpty())
    }

    @Test fun coldWebEntryRetainsDraftThroughFailedSave() = runTest(dispatcher) {
        val repository = FakeCommunityRepository()
        repository.communityProfile.value = null
        val (model, _) = start(repository)
        model.initialize(-1, null, "서울 오픈", 2024, 9)
        assertNull(model.state.value.error)
        repeat(3) { model.next() }
        model.weight("76")
        model.next()
        advanceUntilIdle()
        assertEquals(kr.bjj_oss.profile.R.string.profile_save_error, model.state.value.error)
        model.saveErrorShown()
        assertNull(model.state.value.error)
        assertEquals(CompetitionStep.DIVISION, model.state.value.step)
        assertEquals("76", model.state.value.weight)
        repository.communityProfile.value = CommunityProfileInfo()
        model.next()
        advanceUntilIdle()
        assertEquals(9, repository.saved.single().competitionId)
        assertEquals(76.0, repository.saved.single().weightLimit)
    }

    @Test fun missingEditAndGroupReportConflictOnlyAfterSuccessfulLoad() = runTest(dispatcher) {
        for ((index, key) in listOf(0 to null, -1 to "missing")) {
            val repository = FakeCommunityRepository()
            repository.communityProfile.value = null
            val (model, _) = start(repository)
            model.initialize(index, key, null, null, null)
            assertEquals(kr.bjj_oss.profile.R.string.profile_load_error, model.state.value.error)
            repository.communityProfile.value = CommunityProfileInfo()
            model.initialize(index, key, null, null, null)
            assertEquals(kr.bjj_oss.profile.R.string.profile_division_removed, model.state.value.error)
        }
    }

    @Test fun webEntryStillNotifiesItsCompetition() = runTest(dispatcher) {
        val repository = FakeCommunityRepository()
        val (model, received) = start(repository)
        model.initialize(-1, null, "서울 오픈", 2024, 9)
        repeat(4) { model.next() }
        advanceUntilIdle()

        assertEquals(9, repository.saved.last().competitionId)
        assertEquals(listOf<ProfileChange>(ProfileChange.CompetitionSaved(9)), received)
    }

    @Test fun pastedWeightIsTrimmedInsteadOfIgnored() = runTest(dispatcher) {
        val (model, _) = start(FakeCommunityRepository())
        model.initialize(-1, null, null, null, null)
        model.weight("76kg")
        assertEquals("76", model.state.value.weight)
        model.weight("76.55")
        assertEquals("76.5", model.state.value.weight)
        model.weight("76.5kg")
        assertEquals("76.5", model.state.value.weight)
    }

    @Test fun editPrefillsWholeWeightAndTitleWithYear() = runTest(dispatcher) {
        val record = CompetitionInfo(
            competitionYear = 2026, competitionName = "서울 오픈", competitionRank = "SILVER".toCompetitionRank(),
            uniform = CompetitionUniform.GI, weightLimit = 76.0, weightBound = CompetitionWeightBound.UNDER,
        )
        val (model, _) = start(FakeCommunityRepository(listOf(record)))
        model.initialize(0, null, null, null, null)

        assertEquals("76", model.state.value.weight)
        assertEquals("2026 서울 오픈", model.state.value.originalTitle)
    }

    @Test fun anotherDivisionPrefillsLastWeightAsWholeNumber() = runTest(dispatcher) {
        val (model, _) = start(FakeCommunityRepository())
        model.initialize(-1, null, null, null, null)
        model.next()
        model.name("동네 오픈")
        advanceUntilIdle()
        model.next(); model.next()
        model.weight("76")
        model.next()
        advanceUntilIdle()
        model.anotherDivision()

        assertEquals("76", model.state.value.weight)
    }

    private fun TestScope.start(repository: FakeCommunityRepository): Pair<ModifyCompetitionViewModel, List<ProfileChange>> {
        val changes = ProfileChanges()
        val received = mutableListOf<ProfileChange>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { changes.events.collect { received += it } }
        return ModifyCompetitionViewModel(repository, changes, FakeAnalytics(), SavedStateHandle()) to received
    }
}

private class FakeCommunityRepository(
    competitions: List<CompetitionInfo> = emptyList(),
    private val suggestions: List<CompetitionSuggestion> = emptyList(),
) : CommunityRepository {
    override val communityProfile = MutableStateFlow<CommunityProfileInfo?>(
        CommunityProfileInfo(beltRank = "PURPLE".toBeltRank(), competitions = competitions)
    )
    val saved get() = communityProfile.value?.competitions.orEmpty()

    override suspend fun getCommunityProfile(): AppResult<CommunityProfileInfo> = communityProfile.value?.let { AppResult.Success(it) }
        ?: AppResult.Failure(AppError(AppErrorKind.NETWORK))
    override suspend fun modifyCommunityProfile(update: CommunityProfileUpdate): AppResult<CommunityProfileInfo> =
        AppResult.Success(communityProfile.value!!)

    override suspend fun updateCompetitions(
        transform: (List<CompetitionInfo>) -> List<CompetitionInfo>?,
    ): AppResult<CommunityProfileInfo?> {
        val current = communityProfile.value ?: return AppResult.Failure(AppError(AppErrorKind.NETWORK))
        val entries = transform(current.competitions.orEmpty()) ?: return AppResult.Success(null)
        return AppResult.Success(current.copy(competitions = entries).also { communityProfile.value = it })
    }

    override suspend fun searchCompetitions(keyword: String): AppResult<List<CompetitionSuggestion>> = AppResult.Success(suggestions)
    override fun updateCachedNickname(nickname: String) = Unit
    override fun clearCachedProfile() = Unit
}

private class FakeAnalytics : AnalyticsRepository {
    override val enabled = MutableStateFlow(true)
    override fun setAccount(analyticsId: String?, accountType: String?, method: String?) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun updateAccount(analyticsId: String?, accountType: String?) = Unit
    override fun resetAccountData() = Unit
    override fun setEnabled(value: Boolean) = Unit
    override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) = Unit
    override fun record(name: String, parameters: Map<String, String>, surface: String) = Unit
}
