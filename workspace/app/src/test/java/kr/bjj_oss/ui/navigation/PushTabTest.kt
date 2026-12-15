package kr.bjj_oss.ui.navigation

import kr.bjj_oss.ui.components.DockTab
import org.junit.Assert.assertEquals
import org.junit.Test

class PushTabTest {
    @Test fun pendingDetailUsesItsOwningTab() {
        assertEquals(DockTab.Competition, pushTab("click-id|/competition/56"))
        assertEquals(DockTab.Home, pushTab("click-id|/community/12"))
        assertEquals(DockTab.Home, pushTab("click-id|/community/balance/34"))
    }
}
