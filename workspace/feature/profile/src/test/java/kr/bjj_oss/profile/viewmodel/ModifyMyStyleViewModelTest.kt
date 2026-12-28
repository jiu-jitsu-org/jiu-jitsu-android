package kr.bjj_oss.profile.viewmodel

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.EditorResult
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModifyMyStyleViewModelTest {
    private val analytics = RecordingStyleAnalytics()
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun unchangedEditClosesWithoutToastOrSave() = runTest(dispatcher) {
        val repository = StyleRepository(CommunityProfileInfo(favoritePosition = POSITION.TOP()))
        val (model, results) = start(repository, "position")
        model.completeSelection()
        advanceUntilIdle()

        assertEquals(listOf(EditorResult()), results)
        assertEquals(0, repository.saves)
    }

    @Test fun changedEditSavesAndNamesTheCategory() = runTest(dispatcher) {
        val repository = StyleRepository(CommunityProfileInfo(favoritePosition = POSITION.TOP()))
        val (model, results) = start(repository, "position")
        model.select("GUARD")
        model.completeSelection()
        advanceUntilIdle()

        assertEquals(listOf(EditorResult(R.string.profile_position_saved)), results)
        assertEquals(1, repository.saves)
    }

    @Test fun firstSaveFromEmptyCardRecordsEdit() = runTest(dispatcher) {
        val (model, _) = start(StyleRepository(CommunityProfileInfo()), "position")
        model.select("TOP")
        model.completeSelection()
        advanceUntilIdle()

        assertEquals(listOf("edit"), analytics.profileEditActions)
    }

    @Test fun resavingPreviousRegistrationStepRecordsAdd() = runTest(dispatcher) {
        val (model, _) = start(StyleRepository(CommunityProfileInfo()), "all")
        model.select("TOP")
        model.completeSelection()
        advanceUntilIdle()
        model.back { fail("Expected to return to the position step") }
        model.select("GUARD")
        model.completeSelection()
        advanceUntilIdle()

        assertEquals(listOf("add", "add"), analytics.profileEditActions)
    }

    @Test fun registeringNothingClosesWithoutToast() = runTest(dispatcher) {
        val (model, results) = start(StyleRepository(CommunityProfileInfo()), "all")
        repeat(3) { model.completeSelection(); advanceUntilIdle() }

        assertEquals(listOf(EditorResult()), results)
    }

    @Test fun registeringAnyStyleReportsCompletion() = runTest(dispatcher) {
        val (model, results) = start(StyleRepository(CommunityProfileInfo()), "all")
        model.select("TOP")
        model.completeSelection(); advanceUntilIdle()
        repeat(2) { model.completeSelection(); advanceUntilIdle() }

        assertEquals(listOf(EditorResult(R.string.profile_all_styles_saved)), results)
    }

    @Test fun skipNamesOnlySavedCategoriesInOrder() = runTest(dispatcher) {
        val (model, results) = start(StyleRepository(CommunityProfileInfo()), "all")
        model.select("TOP")
        model.completeSelection(); advanceUntilIdle()
        model.select("SWEEPS")
        model.completeSelection(); advanceUntilIdle()
        model.skip(); advanceUntilIdle()

        assertEquals(listOf(EditorResult(R.string.profile_styles_saved, listOf(R.string.profile_position, R.string.profile_technique))), results)
    }

    @Test fun skipWithNothingSavedClosesWithoutToast() = runTest(dispatcher) {
        val (model, results) = start(StyleRepository(CommunityProfileInfo()), "all")
        model.skip(); advanceUntilIdle()

        assertEquals(listOf(EditorResult()), results)
    }

    private fun TestScope.start(repository: StyleRepository, type: String): Pair<ModifyMyStyleViewModel, List<EditorResult>> {
        val model = ModifyMyStyleViewModel(repository, SavedStateHandle(), analytics)
        val results = mutableListOf<EditorResult>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.events.collect { results += it } }
        model.initialize(type)
        advanceUntilIdle()
        return model to results
    }
}

private class StyleRepository(profile: CommunityProfileInfo) : CommunityRepository {
    override val communityProfile = MutableStateFlow<CommunityProfileInfo?>(profile)
    var saves = 0

    override suspend fun getCommunityProfile(): AppResult<CommunityProfileInfo> = AppResult.Success(communityProfile.value!!)
    override suspend fun modifyCommunityProfile(update: CommunityProfileUpdate): AppResult<CommunityProfileInfo> {
        saves++
        val current = communityProfile.value!!
        val saved = when (update.field) {
            CommunityProfileField.POSITION -> current.copy(favoritePosition = update.favoritePosition)
            CommunityProfileField.TECHNIQUE -> current.copy(favoriteTechnique = update.favoriteTechnique)
            CommunityProfileField.SUBMISSION -> current.copy(favoriteSubmission = update.favoriteSubmission)
            else -> current
        }
        communityProfile.value = saved
        return AppResult.Success(saved)
    }
    override suspend fun updateCompetitions(
        transform: (List<CompetitionInfo>) -> List<CompetitionInfo>?,
    ): AppResult<CommunityProfileInfo?> = AppResult.Success(communityProfile.value)
    override suspend fun searchCompetitions(keyword: String): AppResult<List<CompetitionSuggestion>> = AppResult.Success(emptyList())
    override fun updateCachedNickname(nickname: String) = Unit
    override fun clearCachedProfile() = Unit
}

private class RecordingStyleAnalytics : AnalyticsRepository {
    override val enabled = MutableStateFlow(true)
    override fun setAccount(analyticsId: String?, accountType: String?, method: String?) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun updateAccount(analyticsId: String?, accountType: String?) = Unit
    override fun resetAccountData() = Unit
    override fun setEnabled(value: Boolean) = Unit
    override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) = Unit
    val profileEditActions = mutableListOf<String>()
    override fun record(name: String, parameters: Map<String, String>, surface: String) {
        if (name == "profile_edit") profileEditActions += parameters.getValue("action")
    }
}
