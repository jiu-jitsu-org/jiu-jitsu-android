package kr.bjj_oss.ui.screen

import kr.bjj_oss.ui.RestoredSession
import kr.bjj_oss.ui.state.UiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashActionTest {
    private val offline = UiState.Error(message = "", retryable = true)

    @Test fun waitsForBothChecks() {
        assertEquals(SplashAction.Wait, splashAction(false, null, offline))
        assertEquals(SplashAction.Wait, splashAction(true, true, UiState.Loading))
    }

    @Test fun connectionFailureOnlyYieldsToMandatoryUpdate() {
        assertEquals(SplashAction.Update, splashAction(true, true, offline))
        assertEquals(SplashAction.RetryConnection, splashAction(true, false, offline))
        assertEquals(SplashAction.RetryConnection, splashAction(true, null, offline))
    }

    @Test fun resolvedSessionsContinueAfterUpdateDecision() {
        for (session in RestoredSession.entries) {
            val success = UiState.Success(session)
            assertEquals(SplashAction.Update, splashAction(true, false, success))
            assertEquals(SplashAction.Continue, splashAction(true, null, success))
        }
    }
}
