package kr.bjj_oss.profile.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R

internal enum class HeaderPattern(val label: Int, val dx: Dp, val dy: Dp) {
    BIG_BELT(R.string.profile_pattern_plain, 0.dp, 0.dp),
    OSS_HAND(R.string.profile_pattern_hand, 99.dp, 87.dp),
    BELT_TIP(R.string.profile_pattern_tip, 96.dp, 69.dp),
    WRAP(R.string.profile_pattern_wrap, 92.dp, 72.dp);

    companion object {
        fun from(raw: String?) = entries.firstOrNull { it.name == raw } ?: OSS_HAND
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun ProfileHeaderBackground(rank: BELT_RANK?, raw: String?, centerY: Dp, modifier: Modifier) {
    val color by animateColorAsState(avatarHeaderColor(rank), tween(300, easing = AvatarEaseInOut), label = "headerColor")
    val layer = rank?.let { it to HeaderPattern.from(raw) }
    val transition = updateTransition(layer, label = "headerPattern")
    transition.Crossfade(
        modifier = modifier.clipToBounds().background(color),
        animationSpec = tween(300, easing = AvatarEaseInOut),
        contentKey = { it?.second },
    ) { target ->
        if (target != null) PatternTiles(target.first, target.second, centerY, 1f, Modifier.fillMaxSize())
    }
}

private val handAngles = floatArrayOf(-18f, 12f, -6f, 20f)

@Composable
internal fun PatternTiles(belt: BELT_RANK, design: HeaderPattern, centerY: Dp, scale: Float, modifier: Modifier) {
    if (design == HeaderPattern.BIG_BELT) return
    val hand = painterResource(R.drawable.public_profile_shaka)
    val opacity = if (design == HeaderPattern.WRAP) .154f else .176f
    val ink = if (belt is BELT_RANK.WHITE) Color(0xFF282A30).copy(alpha = opacity * .55f)
        else Color.White.copy(alpha = opacity)
    val tint = ColorFilter.tint(ink)
    Canvas(modifier.clipToBounds()) {
        val pivot = Offset(center.x, centerY.toPx())
        val left = pivot.x - pivot.x / scale
        val top = pivot.y - pivot.y / scale
        val dx = design.dx.toPx()
        val dy = design.dy.toPx()
        scale(scale, pivot) {
            var index = 0
            var row = 0
            var y = top - dy
            while (y < top + size.height / scale) {
                var x = left - dx
                while (x < left + size.width / scale) {
                    translate(x + (row % 2) * dx / 2, y) {
                        when (design) {
                            HeaderPattern.OSS_HAND -> rotate(handAngles[index % 4], Offset(17.dp.toPx(), 16.dp.toPx())) {
                                with(hand) { draw(Size(34.dp.toPx(), 32.dp.toPx()), colorFilter = tint) }
                            }
                            HeaderPattern.BELT_TIP -> rotate(-24f, Offset.Zero) {
                                drawRoundRect(ink, Offset.Zero, Size(34.dp.toPx(), 12.dp.toPx()), CornerRadius(2.dp.toPx()))
                                repeat(2) { bar ->
                                    drawRect(avatarHeaderColor(belt), Offset((12 + 7 * bar).dp.toPx(), 0f),
                                        Size(3.dp.toPx(), 12.dp.toPx()))
                                }
                            }
                            HeaderPattern.WRAP -> rotate(-24f, Offset.Zero) {
                                repeat(2) { band ->
                                    drawRoundRect(ink, Offset(0f, (11 * band).dp.toPx()), Size(32.dp.toPx(), 7.dp.toPx()),
                                        CornerRadius(3.5.dp.toPx()))
                                }
                            }
                            HeaderPattern.BIG_BELT -> Unit
                        }
                    }
                    index++
                    x += dx
                }
                row++
                y += dy
            }
        }
    }
}
