package kr.bjj_oss.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val appScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val bootStrap = FakeBootStrap()
    private val analytics = FakeAnalytics()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private val networkFailure = AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
    private val sessionEnded = AppResult.Failure(AppError(AppErrorKind.SERVER, serverCode = "A0009", sessionExpired = true))

    private fun TestScope.launchModel(
        sessions: FakeSessions,
        network: FakeNetwork = FakeNetwork(connected = false),
    ): Pair<SplashViewModel, MutableList<SplashEffect>> {
        val model = SplashViewModel(bootStrap, sessions, analytics, network, appScope)
        val effects = mutableListOf<SplashEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.effects.collect { effects += it } }
        model.start()
        return model to effects
    }

    @Test fun guestProceedsToLoginWhenVersionCheckFails() = runTest(dispatcher) {
        bootStrap.answer = { networkFailure }
        val (model, effects) = launchModel(FakeSessions(token = null))
        advanceUntilIdle()
        assertEquals(listOf<SplashEffect>(SplashEffect.Unauthenticated(false)), effects)
        assertNull(model.uiState.value.dialog)
        assertEquals(listOf(mapOf("result" to "guest")), analytics.named("session_restore"))
    }

    @Test fun slowVersionCheckIsTreatedAsUpToDateAfterThreeSeconds() = runTest(dispatcher) {
        bootStrap.answer = { awaitCancellation() }
        val (_, effects) = launchModel(FakeSessions(token = null).apply { guestRemembered = true })
        advanceTimeBy(SplashViewModel.VERSION_CHECK_WAIT_MILLIS - 1)
        assertTrue(effects.isEmpty())
        advanceTimeBy(2)
        assertEquals(listOf<SplashEffect>(SplashEffect.Unauthenticated(true)), effects)
    }

    @Test fun versionCheckAndAutoLoginRunTogether() = runTest(dispatcher) {
        bootStrap.answer = { delay(2_000); UP_TO_DATE }
        val sessions = FakeSessions(token = "old").apply { refresh = { delay(2_000); AppResult.Success("new") } }
        val (_, effects) = launchModel(sessions)
        advanceTimeBy(2_001)
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), effects)
        assertEquals(listOf(mapOf("result" to "ok")), analytics.named("session_restore"))
    }

    @Test fun networkFailureKeepsTokensAndAsksToRetry() = runTest(dispatcher) {
        val sessions = FakeSessions(token = "old").apply { refresh = { networkFailure } }
        val (model, effects) = launchModel(sessions)
        advanceUntilIdle()
        assertEquals(SplashDialog.ConnectionFailed, model.uiState.value.dialog)
        assertTrue(effects.isEmpty())
        assertEquals("old", sessions.accessToken.value)
        assertEquals(listOf(mapOf("result" to "fail")), analytics.named("session_restore"))
    }

    @Test fun sessionEndingCodeGoesToLogin() = runTest(dispatcher) {
        val sessions = FakeSessions(token = "old").apply { refresh = { sessionEnded } }
        val (model, effects) = launchModel(sessions)
        advanceUntilIdle()
        assertEquals(listOf<SplashEffect>(SplashEffect.Unauthenticated(false)), effects)
        assertNull(model.uiState.value.dialog)
    }

    @Test fun autoLoginWaitEndsAtTenSecondsButRequestContinuesAndRetryJoinsIt() = runTest(dispatcher) {
        val gate = CompletableDeferred<AppResult<String>>()
        val sessions = FakeSessions(token = "old").apply { refresh = { gate.await() } }
        val (model, effects) = launchModel(sessions)
        advanceTimeBy(SplashViewModel.AUTO_LOGIN_WAIT_MILLIS - 1)
        assertNull(model.uiState.value.dialog)
        advanceTimeBy(2)
        assertEquals(SplashDialog.ConnectionFailed, model.uiState.value.dialog)
        assertEquals(listOf(mapOf("result" to "timeout")), analytics.named("session_restore"))

        model.retry()
        runCurrent()
        gate.complete(AppResult.Success("new"))
        advanceUntilIdle()
        assertEquals(1, sessions.refreshCalls)
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), effects)
    }

    @Test fun retryChecksVersionAgain() = runTest(dispatcher) {
        val sessions = FakeSessions(token = "old").apply { refresh = { networkFailure } }
        val (model, effects) = launchModel(sessions)
        advanceUntilIdle()
        bootStrap.answer = { REQUIRED }
        sessions.refresh = { AppResult.Success("new") }
        model.retry()
        advanceUntilIdle()
        assertEquals(2, bootStrap.calls)
        assertEquals(listOf<SplashEffect>(SplashEffect.UpdateRequired), effects)
    }

    @Test fun lateRetryAfterPromptClosedIsIgnored() = runTest(dispatcher) {
        val sessions = FakeSessions(token = "old")
        val (model, _) = launchModel(sessions)
        advanceUntilIdle()
        model.retry()
        advanceUntilIdle()
        assertEquals(1, sessions.refreshCalls)
    }

    @Test fun requiredUpdateWinsOverConnectionFailure() = runTest(dispatcher) {
        bootStrap.answer = { REQUIRED }
        val sessions = FakeSessions(token = "old").apply { refresh = { networkFailure } }
        val (model, effects) = launchModel(sessions)
        advanceUntilIdle()
        assertEquals(listOf<SplashEffect>(SplashEffect.UpdateRequired), effects)
        assertNull(model.uiState.value.dialog)
    }

    @Test fun recommendedLaterStoresVersionAndProceeds() = runTest(dispatcher) {
        bootStrap.answer = { RECOMMENDED }
        val (model, effects) = launchModel(FakeSessions(token = "old"))
        advanceUntilIdle()
        assertEquals(SplashDialog.RecommendedUpdate("999.0.0"), model.uiState.value.dialog)
        assertTrue(effects.isEmpty())

        model.recommendedLaterTapped()
        advanceUntilIdle()
        assertEquals("999.0.0", bootStrap.dismissed)
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), effects)
        assertEquals(
            listOf("view", "later").map { mapOf("update_type" to "optional", "action" to it, "from" to "launch") },
            analytics.named("app_update_prompt"),
        )
    }

    @Test fun recommendedUpdateTapProceedsWithoutStoringLater() = runTest(dispatcher) {
        bootStrap.answer = { RECOMMENDED }
        val (model, effects) = launchModel(FakeSessions(token = null))
        advanceUntilIdle()
        model.recommendedUpdateTapped()
        advanceUntilIdle()
        assertNull(bootStrap.dismissed)
        assertEquals(listOf<SplashEffect>(SplashEffect.Unauthenticated(false)), effects)
        assertEquals("update", analytics.named("app_update_prompt").last()["action"])
    }

    @Test fun recommendedPromptIsSkippedForDismissedVersionAndPush() = runTest(dispatcher) {
        bootStrap.answer = { RECOMMENDED }
        bootStrap.dismissed = "999.0.0"
        val (_, dismissedEffects) = launchModel(FakeSessions(token = "old"))
        advanceUntilIdle()
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), dismissedEffects)

        bootStrap.dismissed = null
        val model = SplashViewModel(bootStrap, FakeSessions(token = "old"), analytics, FakeNetwork(true), appScope)
        val pushEffects = mutableListOf<SplashEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.effects.collect { pushEffects += it } }
        model.notePendingPush()
        model.start()
        advanceUntilIdle()
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), pushEffects)
        assertTrue(analytics.named("app_update_prompt").isEmpty())
    }

    @Test fun retriesOneSecondAfterNetworkComesBack() = runTest(dispatcher) {
        val network = FakeNetwork(connected = false)
        val sessions = FakeSessions(token = "old").apply { refresh = { networkFailure } }
        val (model, effects) = launchModel(sessions, network)
        advanceUntilIdle()
        sessions.refresh = { AppResult.Success("new") }
        network.isConnected.value = true
        advanceTimeBy(SplashViewModel.RECONNECT_RETRY_DELAY_MILLIS - 1)
        assertEquals(1, sessions.refreshCalls)
        advanceUntilIdle()
        assertEquals(2, sessions.refreshCalls)
        assertEquals(listOf<SplashEffect>(SplashEffect.EnterHome), effects)
        assertNull(model.uiState.value.dialog)
    }

    @Test fun connectedFailureWaitsForDisconnectBeforeAutoRetry() = runTest(dispatcher) {
        val network = FakeNetwork(connected = true)
        val sessions = FakeSessions(token = "old").apply { refresh = { networkFailure } }
        val (model, _) = launchModel(sessions, network)
        advanceUntilIdle()
        advanceTimeBy(60_000)
        assertEquals(1, sessions.refreshCalls)
        assertEquals(SplashDialog.ConnectionFailed, model.uiState.value.dialog)

        network.isConnected.value = false
        runCurrent()
        network.isConnected.value = true
        advanceUntilIdle()
        assertEquals(2, sessions.refreshCalls)
    }
}
