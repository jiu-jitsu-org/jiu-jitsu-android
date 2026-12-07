package kr.bjj_oss.web

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun WebRootTopBar(
    statusBarHeight: androidx.compose.ui.unit.Dp,
    tint: Color?, glass: Boolean, dimmed: Boolean, enabled: Boolean,
    loggedIn: Boolean, hasUnread: Boolean,
    onNotifications: () -> Unit, onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val white = Color(0xFFFAFAFA)
    val clearGlass = glass && tint == null
    val background by animateColorAsState(tint ?: if (glass) Color.Transparent else white,
        tween(200, easing = EaseOut), label = "homeBackground")
    val foreground by animateColorAsState(if (tint != null) white else Color(0xFF292A2E),
        tween(200, easing = EaseOut), label = "homeContent")
    val dimAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.4f else 0f,
        animationSpec = if (dimmed) tween(300, easing = EaseOut)
            else tween(200, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
        label = "homeSheetDim",
    )
    val scrim = Color.Black.copy(alpha = dimAlpha)
    fun contentColor(color: Color) = if (clearGlass) scrim.compositeOver(color) else color
    val iconColor = contentColor(foreground)
    Surface(modifier = modifier, color = background) {
        Box {
            Row(Modifier.fillMaxWidth().padding(top = statusBarHeight).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 8.dp).heightIn(min = 48.dp)
                .semantics { if (dimmed) hideFromAccessibility() },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(kr.bjj_oss.ui.R.drawable.belt_crowd_logo), stringResource(R.string.web_home),
                    Modifier.height(20.dp).aspectRatio(271f / 98f).semantics { heading() }, tint = iconColor)
                Spacer(Modifier.weight(1f))
                if (loggedIn) {
                    val unread = stringResource(R.string.web_unread_notifications)
                    IconButton(onNotifications, enabled = enabled && !dimmed,
                        modifier = Modifier.size(48.dp).semantics { if (hasUnread) stateDescription = unread }) {
                        Box(Modifier.size(24.dp)) {
                            Icon(painterResource(R.drawable.web_home_inbox), stringResource(R.string.web_notifications), tint = iconColor)
                            if (hasUnread) Box(Modifier.align(Alignment.TopEnd).offset(y = (-1).dp)
                                .size(8.dp).background(contentColor(tint ?: white), CircleShape),
                                contentAlignment = Alignment.Center) {
                                Spacer(Modifier.size(6.dp).background(contentColor(Color(0xFFFF3B40)), CircleShape))
                            }
                        }
                    }
                }
                IconButton(onSearch, Modifier.size(48.dp), enabled = enabled && !dimmed) {
                    Icon(painterResource(R.drawable.web_home_search), stringResource(R.string.web_search), Modifier.size(24.dp), tint = iconColor)
                }
            }
            if (tint == null && !glass) HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = Color(0xFFEDEFEF))
            if (!clearGlass && dimAlpha > 0f) Spacer(Modifier.matchParentSize().background(scrim))
        }
    }
}
