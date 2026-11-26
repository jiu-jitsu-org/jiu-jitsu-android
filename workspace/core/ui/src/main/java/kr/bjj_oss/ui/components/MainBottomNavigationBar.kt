package kr.bjj_oss.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import kr.bjj_oss.ui.R

/**
 * iOS 도크의 표시 전용 컴포넌트. NavController를 받지 않고 선택/명령을 app으로 돌려보낸다.
 * 기본 272×62dp / 네 칸 360×62dp. 접근성 글자 배율과 좁은 창에서는 높이/폭을 보완한다.
 * 숨김은 실제 레이어 이동 + 터치 비활성 + semantics 제거를 함께 적용한다.
 */
@Composable
fun MainBottomNavigationBar(
    selectedTab: DockTab,
    shown: Boolean,
    showsTopItem: Boolean,
    onTabSelected: (DockTab) -> Unit,
    onScrollToTop: () -> Unit,
    backdrop: GraphicsLayer?,
    modifier: Modifier = Modifier,
    bottomGap: Dp = 0.dp,
) {
    BoxWithConstraints(modifier) {
        val count = if (showsTopItem) 4 else 3
        // 360dp보다 좁은 창에서도 마지막 액션을 자르지 않는 Android 적응 정책.
        val targetWidth = minOf(88.dp * count + 8.dp, maxWidth)
        val width by animateDpAsState(targetWidth, tween(500), label = "dockWidth")
        val itemWidth = (targetWidth - 8.dp) / count
        val slotHeight = maxOf(54.dp, with(androidx.compose.ui.platform.LocalDensity.current) {
            MaterialTheme.typography.headlineSmall.fontSize.toDp() * 1.25f + 38.dp
        })
        val progress by animateFloatAsState(if (shown) 0f else 1f, tween(500, easing = FastOutSlowInEasing), label = "dockVisibility")
        val topAlpha by animateFloatAsState(if (showsTopItem) 1f else 0f, tween(500), label = "topItemOpacity")
        val selectedOffset by animateDpAsState(itemWidth * selectedTab.ordinal, tween(500), label = "dockSelection")
        val unavailable = if (shown) Modifier else Modifier.clearAndSetSemantics { }
        Box(
            Modifier.align(Alignment.BottomCenter).width(width).height(slotHeight + 8.dp)
                .graphicsLayer { translationY = (size.height + bottomGap.toPx() + 24.dp.toPx()) * progress }
                .then(unavailable).dockGlassShadow().clip(CircleShape)
        ) {
            DockGlassSurface(backdrop, Modifier.matchParentSize())
            Box(Modifier.padding(4.dp).offset(x = selectedOffset).width(itemWidth).height(slotHeight)
                .clip(CircleShape).background(Color(0xFFD7D8D9)))
            Row(Modifier.padding(4.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                DockTab.entries.forEach { tab ->
                    val label = stringResource(when (tab) {
                        DockTab.Home -> R.string.dock_home
                        DockTab.Competition -> R.string.dock_competition
                        DockTab.My -> R.string.dock_my
                    })
                    DockItem(label, when (tab) {
                        DockTab.Home -> R.drawable.dock_home
                        DockTab.Competition -> R.drawable.dock_competition
                        DockTab.My -> R.drawable.dock_my
                    }, if (selectedTab == tab) Color(0xFF0091FF) else Color(0xFF70737C),
                        Modifier.width(itemWidth).height(slotHeight).clip(CircleShape)
                            .selectable(selectedTab == tab, enabled = shown, role = Role.Tab) { onTabSelected(tab) })
                }
                if (showsTopItem || topAlpha > 0f) DockItem(stringResource(R.string.dock_scroll_to_top), R.drawable.dock_chevron_left,
                    Color(0xFF70737C), Modifier.width(itemWidth).height(slotHeight).clip(CircleShape)
                        .graphicsLayer { alpha = topAlpha }
                        .then(if (showsTopItem) Modifier else Modifier.clearAndSetSemantics { })
                        .clickable(enabled = shown && showsTopItem, role = Role.Button, onClick = onScrollToTop), top = true)
            }
        }
    }
}

@Composable
private fun DockItem(label: String, icon: Int, tint: Color, modifier: Modifier, top: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(painterResource(icon), null, Modifier.size(24.dp).then(if (top) Modifier.rotate(90f) else Modifier),
            tint = if (top) Color(0xFF292A2E) else tint)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.headlineSmall, color = tint, maxLines = 1)
    }
}

/** 원형 액션은 탭이 아니다. 선택 semantics를 주지 않으며, 사라지는 동안에도 클릭을 막는다. */
@Composable
fun DockScrollToTop(shown: Boolean, backdrop: GraphicsLayer?, onClick: () -> Unit, modifier: Modifier = Modifier, bottomGap: Dp = 0.dp) {
    val progress by animateFloatAsState(if (shown) 0f else 1f, tween(500), label = "topCircle")
    Box(modifier.size(48.dp).graphicsLayer {
        translationY = (size.height + bottomGap.toPx() + 24.dp.toPx()) * progress
        alpha = 1f - progress
    }.then(if (shown) Modifier else Modifier.clearAndSetSemantics { }).dockGlassShadow().clip(CircleShape)
        .clickable(enabled = shown, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        DockGlassSurface(backdrop, Modifier.matchParentSize())
        Icon(painterResource(R.drawable.dock_chevron_left), stringResource(R.string.dock_scroll_to_top),
            Modifier.size(24.dp).rotate(90f), tint = Color(0xFF292A2E))
    }
}

