package kr.bjj_oss.profile.screen

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kr.bjj_oss.model.CompetitionInfo
import kr.bjj_oss.profile.components.MedalIcon
import kr.bjj_oss.profile.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

internal fun competitionCharacter(belt: String?, rank: String?) = when ("${belt?.lowercase()}-${rank?.lowercase()}") {
    "black-bronze" -> R.drawable.competition_black_bronze
    "black-gold" -> R.drawable.competition_black_gold
    "black-participation" -> R.drawable.competition_black_participation
    "black-silver" -> R.drawable.competition_black_silver
    "blue-bronze" -> R.drawable.competition_blue_bronze
    "blue-gold" -> R.drawable.competition_blue_gold
    "blue-participation" -> R.drawable.competition_blue_participation
    "blue-silver" -> R.drawable.competition_blue_silver
    "brown-bronze" -> R.drawable.competition_brown_bronze
    "brown-gold" -> R.drawable.competition_brown_gold
    "brown-participation" -> R.drawable.competition_brown_participation
    "brown-silver" -> R.drawable.competition_brown_silver
    "purple-bronze" -> R.drawable.competition_purple_bronze
    "purple-gold" -> R.drawable.competition_purple_gold
    "purple-participation" -> R.drawable.competition_purple_participation
    "purple-silver" -> R.drawable.competition_purple_silver
    "white-bronze" -> R.drawable.competition_white_bronze
    "white-gold" -> R.drawable.competition_white_gold
    "white-participation" -> R.drawable.competition_white_participation
    "white-silver" -> R.drawable.competition_white_silver
    else -> null
}

private data class MedalLayout(val x: Float, val y: Float, val diameter: Float)

private val medalLayouts = mapOf(
    "WHITE" to MedalLayout(.4142f, .7851f, .2690f),
    "BLUE" to MedalLayout(.4648f, .7701f, .2621f),
    "PURPLE" to MedalLayout(.5314f, .7695f, .2632f),
    "BROWN" to MedalLayout(.5530f, .7776f, .2655f),
    "BLACK" to MedalLayout(.4436f, .7810f, .2678f),
)

@Composable
internal fun CompetitionStage(entry: CompetitionInfo?, profileBelt: String?, celebrate: Boolean) {
    val asset = competitionCharacter(entry?.belt?.name ?: profileBelt, entry?.competitionRank?.name)
    val motion = android.animation.ValueAnimator.areAnimatorsEnabled() && celebrate
    val rise = remember { Animatable(if (motion) 0f else 1f) }
    val confetti = remember { Animatable(0f) }
    val emphasis = remember { Animatable(0f) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, motion) {
        if (!motion) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { rise.animateTo(1f, tween(500, easing = CubicBezierEasing(.16f, 1f, .3f, 1f))) }
            if (entry?.competitionRank?.name != "PARTICIPATION" && asset != null) launch {
                if (emphasis.value == 0f) delay(420)
                emphasis.animateTo(1f, tween(500, easing = LinearEasing))
            }
            launch {
                delay(if (asset == null) 220 else 440)
                confetti.animateTo(1f, tween(1800, easing = LinearEasing))
            }
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 400.dp).background(Color(0xFFF7F8FA))
        .clipToBounds(), contentAlignment = Alignment.BottomCenter) {
        val image = Modifier.padding(bottom = 14.dp).graphicsLayer {
            translationY = (1f - rise.value) * (if (asset == null) 40.dp.toPx() else size.height * 1.05f)
        }
        if (asset != null) {
            val painter = painterResource(asset)
            val layout = medalLayouts[entry?.belt?.name ?: profileBelt]
            Image(painter, null, image.height(380.dp).aspectRatio(painter.intrinsicSize.width / painter.intrinsicSize.height)
                .drawWithContent {
                    drawContent()
                    val t = emphasis.value
                    if (layout == null || t <= 0f || t >= 1f) return@drawWithContent
                    val center = Offset(size.width * layout.x, size.height * layout.y)
                    val radius = size.height * layout.diameter / 2
                    val mask = Path().apply { addOval(Rect(center, radius)) }
                    val pulse = if (t < .4f) t / .4f else ((.95f - t) / .55f).coerceAtLeast(0f)
                    scale(1f + .18f * pulse, center) {
                        clipPath(mask) {
                            this@drawWithContent.drawContent()
                            val x = center.x + radius * (4 * t - 2)
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent,
                                Color.White.copy(alpha = .85f), Color.Transparent), x - radius * .45f, x + radius * .45f))
                        }
                    }
                })
        }
        else MedalIcon(entry?.competitionRank, image.size(88.dp))
        if (motion) Canvas(Modifier.matchParentSize()) {
            val t = confetti.value
            if (t <= 0f || t >= 1f) return@Canvas
            val random = Random(71)
            val colors = listOf(Color(0xFFFFD152), Color(0xFF6499FA), Color(0xFFE99FAF), Color(0xFF92CFBA))
            repeat(40) { index ->
                val x = random.nextFloat() * size.width
                val y = (t * 1.65f - random.nextFloat() * .65f) * size.height
                drawRect(colors[index % colors.size], Offset(x, y), Size(4.dp.toPx(), 8.dp.toPx()), alpha = 1f - t)
            }
        }
    }
}
