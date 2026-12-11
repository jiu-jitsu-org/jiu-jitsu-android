package kr.bjj_oss.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionPolicyTest {
    private fun policy(min: String, now: String) = AppVersionInfo(minVersion = min, nowVersion = now, needForceUpdate = false)

    @Test fun comparesEachPartAsNumber() {
        assertTrue(compareAppVersions("1.10.0", "1.9.0") > 0)
        assertTrue(compareAppVersions("1.0.9", "1.0.10") < 0)
    }

    @Test fun missingAndNonNumericPartsCountAsZero() {
        assertEquals(0, compareAppVersions("1.0", "1.0.0"))
        assertEquals(0, compareAppVersions("1.x.0", "1.0"))
        assertEquals(0, compareAppVersions(" 1.2 ", "1.2.0"))
    }

    @Test fun belowMinimumIsRequired() {
        assertEquals(AppUpdateRequirement.Required, policy("1.1.0", "1.2.0").requirement("1.0.9"))
    }

    @Test fun betweenMinimumAndLatestIsRecommended() {
        assertEquals(AppUpdateRequirement.Recommended("1.2.0"), policy("1.0.0", "1.2.0").requirement("1.0.0"))
        assertEquals(AppUpdateRequirement.Recommended("1.2.0"), policy("1.0.0", "1.2.0").requirement("1.1.9"))
    }

    @Test fun latestOrNewerIsUpToDate() {
        assertEquals(AppUpdateRequirement.UpToDate, policy("1.0.0", "1.2.0").requirement("1.2.0"))
        assertEquals(AppUpdateRequirement.UpToDate, policy("1.0.0", "1.2.0").requirement("1.3.0"))
    }
}
