package kr.bjj_oss.profile.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R
import kotlin.math.ceil
import kotlin.math.floor

@Composable
internal fun AvatarHeaderPattern(rank: BELT_RANK?, pattern: String?, centerY: Dp, modifier: Modifier) {
    Crossfade(rank to pattern, modifier.clipToBounds(), tween(300, easing = AvatarEaseInOut), label = "headerPattern") { (belt, design) ->
        if (belt == null || design == "BIG_BELT") return@Crossfade
        val hand = painterResource(R.drawable.public_profile_shaka)
        Canvas(Modifier.fillMaxSize()) {
            val tip = design == "BELT_TIP"
            val wrap = design == "WRAP"
            val dx = (if (tip) 96 else if (wrap) 92 else 99).dp.toPx()
            val dy = (if (tip) 69 else if (wrap) 72 else 87).dp.toPx()
            val opacity = (if (wrap) .14f else .16f) * 1.1f
            val ink = if (belt is BELT_RANK.WHITE) Color(0xFF282A30).copy(alpha = opacity * .55f)
                else Color.White.copy(alpha = opacity)
            val anchorY = centerY.toPx()
            val columns = ceil(center.x / dx).toInt() + 1
            val rows = (floor(-anchorY / dy).toInt() - 1)..ceil((size.height - anchorY) / dy).toInt()
            for (row in rows) for (column in -columns..columns) {
                val x = center.x + (column + if (row % 2 != 0) .5f else 0f) * dx
                translate(x, anchorY + row * dy) {
                    if (tip || wrap) rotate(-24f, Offset.Zero) {
                        if (tip) {
                            drawRoundRect(ink, Offset.Zero, Size(34.dp.toPx(), 12.dp.toPx()), CornerRadius(2.dp.toPx()))
                            repeat(2) { index ->
                                drawRect(avatarHeaderColor(belt), Offset((12 + 7 * index).dp.toPx(), 0f),
                                    Size(3.dp.toPx(), 12.dp.toPx()))
                            }
                        } else repeat(2) { band ->
                            drawRoundRect(ink, Offset(0f, (11 * band).dp.toPx()), Size(32.dp.toPx(), 7.dp.toPx()),
                                CornerRadius(3.5.dp.toPx()))
                        }
                    } else {
                        val turn = when (Math.floorMod(row + column, 4)) {
                            0 -> -18f
                            1 -> 12f
                            2 -> -6f
                            else -> 20f
                        }
                        rotate(turn, Offset(17.dp.toPx(), 16.dp.toPx())) {
                            with(hand) { draw(Size(34.dp.toPx(), 32.dp.toPx()), colorFilter = ColorFilter.tint(ink)) }
                        }
                    }
                }
            }
        }
    }
}
