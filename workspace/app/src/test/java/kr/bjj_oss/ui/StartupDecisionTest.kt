package kr.bjj_oss.ui

import kr.bjj_oss.model.AppUpdateRequirement.Recommended
import kr.bjj_oss.model.AppUpdateRequirement.Required
import kr.bjj_oss.model.AppUpdateRequirement.UpToDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** iOS SplashFeature.finishIfReady 순서: 꼭 필요 → 연결 실패 → 권장 → 진행. */
class StartupDecisionTest {
    @Test fun requiredUpdateWinsOverConnectionFailure() {
        assertEquals(StartupDecision.UpdateRequired, decideStartup(Required, StartupLogin.ConnectionFailed, false, null))
        assertEquals(StartupDecision.UpdateRequired, decideStartup(Required, StartupLogin.Guest, true, null))
    }

    @Test fun connectionFailureWinsOverRecommendedUpdate() {
        assertEquals(StartupDecision.ConnectionFailed, decideStartup(Recommended("2.0.0"), StartupLogin.ConnectionFailed, false, null))
    }

    @Test fun recommendedUpdateIsAskedOncePerVersionAndNotForPush() {
        assertEquals(StartupDecision.RecommendedUpdate("2.0.0"), decideStartup(Recommended("2.0.0"), StartupLogin.Guest, false, "1.9.0"))
        assertEquals(StartupDecision.Proceed(StartupLogin.Guest), decideStartup(Recommended("2.0.0"), StartupLogin.Guest, false, "2.0.0"))
        assertEquals(StartupDecision.Proceed(StartupLogin.Authenticated), decideStartup(Recommended("2.0.0"), StartupLogin.Authenticated, true, null))
    }

    @Test fun upToDateProceedsWithLoginResult() {
        assertEquals(StartupDecision.Proceed(StartupLogin.SessionEnded), decideStartup(UpToDate, StartupLogin.SessionEnded, false, null))
    }
}
