package kr.bjj_oss.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kr.bjj_oss.ui.components.DockTab
import kr.bjj_oss.ui.components.TabRootScroll
import kotlin.math.abs

/**
 * iOS AppTabView의 도크 상태 기계. UI/웹 DOM을 소유하지 않으므로 임계값을 독립 검증한다.
 * 숨김 의도는 공통 하나, 깊은 위치와 방향 기준점은 탭별이다. 시트는 숨김 의도를 덮어쓰지 않는다.
 */
class TabDockController(initialTab: DockTab = DockTab.Home) {
    var selected by mutableStateOf(initialTab); private set
    var hidden by mutableStateOf(false); private set
    var rootInFront by mutableStateOf(false); private set
    private var away by mutableStateOf(emptySet<DockTab>())
    private var sheetTab by mutableStateOf<DockTab?>(null)
    // 매 px마다 Compose를 갱신하지 않는다. 가시 상태가 바뀔 때만 위 snapshot state가 변한다.
    private val lastOffsets = mutableMapOf<DockTab, Float>()
    val showsTopItem get() = selected != DockTab.My && selected in away
    val barShown get() = rootInFront && !hidden && sheetTab != selected
    val circleShown get() = rootInFront && hidden && showsTopItem && sheetTab != selected

    fun select(tab: DockTab) {
        if (selected == tab) return
        selected = tab
        hidden = false
    }

    fun updateRootVisibility(value: Boolean) {
        if (value && !rootInFront) hidden = false
        rootInFront = value
    }

    fun sheet(tab: DockTab, open: Boolean) {
        if (open) sheetTab = tab else if (sheetTab == tab) sheetTab = null
    }

    fun scroll(tab: DockTab, event: TabRootScroll) {
        val offset = event.offset.coerceIn(0f, event.maxOffset.coerceAtLeast(0f))
        away = if (offset > 400f) away + tab else away - tab
        if (tab != selected || !rootInFront) return
        val last = lastOffsets[tab] ?: offset
        when {
            offset <= 44f -> { lastOffsets[tab] = offset; hidden = false }
            !event.isUserScrolling -> lastOffsets[tab] = offset
            abs(offset - last) >= 8f -> { lastOffsets[tab] = offset; hidden = offset > last }
        }
        // 최초 이벤트가 44dp보다 깊으면 원본처럼 방향 판정을 유보한다.
        // 레이아웃/초기 위치 보고(비사용자 이벤트)가 정상 기준점을 설정한다.
    }
}
