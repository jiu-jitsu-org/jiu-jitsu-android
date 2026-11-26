package kr.bjj_oss.ui.navigation

import kr.bjj_oss.ui.components.DockTab
import kr.bjj_oss.ui.components.TabRootScroll
import org.junit.Assert.*
import org.junit.Test

/** iOS 명세의 경계값/복귀/비활성 보고를 UI 프레임과 무관하게 검증한다. */
class TabDockControllerTest {
    private fun controller() = TabDockController().apply { updateRootVisibility(true) }
    private fun TabDockController.at(offset: Float, user: Boolean = true, max: Float = 1000f, tab: DockTab = DockTab.Home) =
        scroll(tab, TabRootScroll(offset, max, user))

    @Test fun eightDpMovementAccumulatesFromLastAcceptedOffset() {
        val dock = controller()
        dock.at(100f, user = false)
        dock.at(107f); assertTrue(dock.barShown)
        dock.at(108f); assertFalse(dock.barShown)
        dock.at(101f); assertTrue(dock.hidden)
        dock.at(100f); assertTrue(dock.barShown)
    }

    @Test fun topAndAwayThresholdsUseInclusive44AndExclusive400() {
        val dock = controller()
        dock.at(100f, user = false); dock.at(400f)
        assertFalse(dock.showsTopItem); assertFalse(dock.circleShown)
        dock.at(401f)
        assertTrue(dock.circleShown)
        dock.at(44f, user = false)
        assertTrue(dock.barShown); assertFalse(dock.showsTopItem)
    }

    @Test fun upwardScrollAtDepthShowsFourItemsAndPreservesSelection() {
        val dock = controller()
        dock.at(450f, user = false); dock.at(500f); dock.at(492f)
        assertTrue(dock.barShown); assertTrue(dock.showsTopItem)
        assertFalse(dock.circleShown); assertEquals(DockTab.Home, dock.selected)
    }

    @Test fun programmaticMovementKeepsIntentUntilReachingTop() {
        val dock = controller()
        dock.at(100f, user = false); dock.at(500f)
        dock.at(200f, user = false); assertTrue(dock.hidden)
        dock.at(44f, user = false); assertFalse(dock.hidden)
    }

    @Test fun overscrollIsClampedBeforeDirectionAndDepthDecisions() {
        val dock = controller()
        dock.at(500f, user = false); dock.at(600f)
        dock.at(550f, max = 500f)
        assertTrue(dock.barShown)
        dock.at(650f, max = 500f); assertTrue(dock.barShown)
        dock.at(-50f); assertTrue(dock.barShown); assertFalse(dock.showsTopItem)
        dock.at(999f, max = -1f); assertFalse(dock.showsTopItem)
    }

    @Test fun inactiveTabsAndCoveredRootDoNotChangeHiddenIntent() {
        val dock = controller()
        dock.at(100f, user = false); dock.at(500f)
        dock.at(0f, tab = DockTab.Competition); assertTrue(dock.hidden)
        dock.updateRootVisibility(false)
        dock.at(0f); assertTrue(dock.hidden); assertFalse(dock.barShown)
        dock.updateRootVisibility(true); assertTrue(dock.barShown)
    }

    @Test fun sheetTemporarilySuppressesBothControlsWithoutChangingScrollIntent() {
        val dock = controller()
        dock.at(100f, user = false); dock.at(500f)
        dock.sheet(DockTab.Home, true)
        assertFalse(dock.barShown); assertFalse(dock.circleShown); assertTrue(dock.hidden)
        dock.sheet(DockTab.Competition, false); assertFalse(dock.circleShown)
        dock.sheet(DockTab.Home, false); assertTrue(dock.circleShown)
    }

    @Test fun myNeverShowsScrollToTopAndTabChangeRestoresDock() {
        val dock = controller()
        dock.select(DockTab.My)
        dock.at(100f, user = false, tab = DockTab.My); dock.at(500f, tab = DockTab.My)
        assertTrue(dock.hidden); assertFalse(dock.circleShown); assertFalse(dock.showsTopItem)
        dock.select(DockTab.Home); assertTrue(dock.barShown)
    }

    @Test fun missingInitialAnchorDoesNotGuessDirectionAndSameTabDoesNotReset() {
        val dock = controller()
        dock.at(100f); dock.at(200f); assertTrue(dock.barShown)
        dock.at(200f, user = false); dock.at(208f); assertTrue(dock.hidden)
        dock.select(DockTab.Home); assertTrue(dock.hidden)
    }

    @Test fun returningToDeepHomePreservesAwayState() {
        val dock = controller()
        dock.at(500f, user = false)
        dock.select(DockTab.My); dock.select(DockTab.Home)
        assertTrue(dock.barShown); assertTrue(dock.showsTopItem)
        dock.updateRootVisibility(false); dock.updateRootVisibility(true)
        assertTrue(dock.barShown); assertTrue(dock.showsTopItem)
    }
}
