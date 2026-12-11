package kr.bjj_oss.ui.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kr.bjj_oss.ui.FakeAnalytics
import kr.bjj_oss.ui.FakeBootStrap
import kr.bjj_oss.ui.RECOMMENDED
import kr.bjj_oss.ui.REQUIRED
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val bootStrap = FakeBootStrap()
    private val analytics = FakeAnalytics()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun prompt(action: String, from: String) = mapOf("update_type" to "force", "action" to action, "from" to from)

    @Test fun launchPromptIsShownOnceAndUpdateTapKeepsIt() {
        val model = AppUpdateViewModel(bootStrap, analytics)
        model.requiredOnLaunch()
        model.requiredOnLaunch()
        model.updateTapped()
        assertEquals("launch", model.requiredFrom.value)
        assertEquals(listOf(prompt("view", "launch"), prompt("update", "launch")), analytics.named("app_update_prompt"))
    }

    @Test fun resumeShowsOnlyRequiredUpdate() = runTest(dispatcher) {
        bootStrap.answer = { RECOMMENDED }
        val model = AppUpdateViewModel(bootStrap, analytics)
        model.recheckOnResume()
        advanceUntilIdle()
        assertNull(model.requiredFrom.value)

        bootStrap.answer = { REQUIRED }
        model.recheckOnResume()
        advanceUntilIdle()
        assertEquals("resume", model.requiredFrom.value)
        assertEquals(listOf(prompt("view", "resume")), analytics.named("app_update_prompt"))

        model.recheckOnResume()
        advanceUntilIdle()
        assertEquals(2, bootStrap.calls)
    }

    @Test fun slowResumeCheckGivesUpAfterThreeSeconds() = runTest(dispatcher) {
        bootStrap.answer = { kotlinx.coroutines.awaitCancellation() }
        val model = AppUpdateViewModel(bootStrap, analytics)
        model.recheckOnResume()
        advanceTimeBy(kr.bjj_oss.ui.SplashViewModel.VERSION_CHECK_WAIT_MILLIS + 1)
        bootStrap.answer = { REQUIRED }
        model.recheckOnResume()
        advanceUntilIdle()
        assertEquals("resume", model.requiredFrom.value)
    }
}
