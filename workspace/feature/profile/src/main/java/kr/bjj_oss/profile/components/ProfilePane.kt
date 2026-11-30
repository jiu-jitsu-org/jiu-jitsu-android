package kr.bjj_oss.profile.components

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import kr.bjj_oss.ui.belt.LocalBeltFold
import kotlin.math.roundToInt

/** 스크롤 영역 전체를 힌지 한쪽에서 측정해 스크롤 중에도 카드와 터치 영역이 힌지를 가로지르지 않게 한다. */
@Composable
internal fun ProfilePane(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val fold = LocalBeltFold.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    Layout(
        // The tab host translates inactive tabs off-screen. Root coordinates in that
        // state are not system insets; descendants must inherit the window insets.
        content = { Box(Modifier.clipToBounds(), content = content) },
        modifier = modifier.onGloballyPositioned { origin = it.positionInWindow() },
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        // WindowManager는 창 기준 px를 반환한다. 현재 레이아웃의 창 내 원점을 빼야 부모 여백만큼 힌지가 밀리지 않는다.
        val hinge = fold?.boundsInWindow?.translate(-origin.x.roundToInt(), -origin.y.roundToInt())
        val pane = when {
            hinge == null || hinge.right <= 0 || hinge.left >= w || hinge.bottom <= 0 || hinge.top >= h -> IntRect(0, 0, w, h)
            fold.horizontal -> {
                val upper = hinge.top.coerceIn(0, h)
                val lower = hinge.bottom.coerceIn(0, h)
                if (upper >= h - lower) IntRect(0, 0, w, upper) else IntRect(0, lower, w, h)
            }
            else -> {
                val left = hinge.left.coerceIn(0, w)
                val right = hinge.right.coerceIn(0, w)
                val preferLeft = left > w - right || (left == w - right && layoutDirection == LayoutDirection.Ltr)
                if (preferLeft) IntRect(0, 0, left, h) else IntRect(right, 0, w, h)
            }
        }
        val child = measurables.single().measure(Constraints.fixed(pane.width, pane.height))
        layout(w, h) { child.place(pane.left, pane.top) }
    }
}
