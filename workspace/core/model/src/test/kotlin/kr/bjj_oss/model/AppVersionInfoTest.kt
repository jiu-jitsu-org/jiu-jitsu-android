package kr.bjj_oss.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionInfoTest {
    @Test fun comparesNumericComponentsAndIgnoresForceFlag() {
        for (flag in listOf(false, true)) {
            val policy = AppVersionInfo("1.9.0", "1.10.0", flag)
            assertEquals(UpdateRequirement.Force, policy.requirement("0.9.0"))
            assertEquals(UpdateRequirement.Optional, policy.requirement("1.9"))
            assertEquals(UpdateRequirement.Optional, policy.requirement("1.9.99"))
            assertEquals(UpdateRequirement.Current, policy.requirement("1.10"))
            assertEquals(UpdateRequirement.Current, policy.requirement("2.0.0"))
        }
    }
}
