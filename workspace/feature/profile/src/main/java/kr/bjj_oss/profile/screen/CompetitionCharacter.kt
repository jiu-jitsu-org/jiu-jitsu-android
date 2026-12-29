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
import kr.bjj_oss.model.BELT_RANK_LIST
import kr.bjj_oss.model.CompetitionInfo
import kr.bjj_oss.profile.components.MedalIcon
import kr.bjj_oss.profile.components.beltBodyColor
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.theme.Black
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.math.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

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

internal val CompetitionStageColor = Color(0xFFF7F8FA)

@Composable
internal fun CompetitionStage(entry: CompetitionInfo?, profileBelt: String?, celebrate: Boolean, modifier: Modifier = Modifier) {
    val asset = competitionCharacter(entry?.belt?.name ?: profileBelt, entry?.competitionRank?.name)
    val motion = android.animation.ValueAnimator.areAnimatorsEnabled() && celebrate
    val rise = remember { Animatable(if (motion) 0f else 1f) }
    val owner = LocalLifecycleOwner.current
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val pieces = remember(stageSize, density) {
        if (stageSize == IntSize.Zero) emptyList() else burst(stageSize.width / density, stageSize.height / density)
    }
    var frame by remember(pieces) { mutableIntStateOf(0) }
    LaunchedEffect(owner, motion, pieces) {
        if (!motion || pieces.isEmpty()) return@LaunchedEffect
        val width = stageSize.width / density
        val bottom = stageSize.height / density + 16
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (frame == 0) delay(if (asset == null) 220 else 440)
            var previous = withFrameNanos { it }
            var remainder = 0f
            // 완료 화면에 있는 동안 계속 내린다. 화면을 떠나거나 앱이 가려지면 이 루프도 멈춘다(iOS).
            while (true) {
                val now = withFrameNanos { it }
                // 계속 내리므로 120Hz 기기에서도 60번까지만 그린다. 계산 간격(1/120초)은 그대로라 움직임은 같다(iOS).
                if (now - previous < 15_000_000L) continue
                remainder += ((now - previous) / 1e9f).coerceIn(0f, .05f)
                previous = now
                while (remainder >= 1f / 120) {
                    pieces.forEach { it.advance(1f / 120); it.recycle(width, bottom) }
                    remainder -= 1f / 120
                }
                frame++
            }
        }
    }
    val emphasis = remember { Animatable(0f) }
    LaunchedEffect(owner, motion) {
        if (!motion) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { rise.animateTo(1f, tween(500, easing = CubicBezierEasing(.16f, 1f, .3f, 1f))) }
            if (entry?.competitionRank?.name != "PARTICIPATION" && asset != null) launch {
                if (emphasis.value == 0f) delay(420)
                emphasis.animateTo(1f, tween(500, easing = LinearEasing))
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().fillMaxHeight().background(CompetitionStageColor)
        .onSizeChanged { stageSize = it }.clipToBounds(), contentAlignment = Alignment.BottomCenter) {
        // 같은 Box에서는 뒤에 선언한 자식이 위에 그려진다. 메달 강조 효과까지 꽃가루 앞으로 오게 한다.
        if (motion) Canvas(Modifier.matchParentSize()) {
            if (frame == 0) return@Canvas
            pieces.forEachIndexed { index, piece ->
                val center = Offset(piece.x * density, piece.y * density)
                rotate(piece.phase * 25, center) {
                    val facing = abs(cos(piece.phase))
                    val paper = Size((3 + 4 * facing) * density, 10 * density)
                    drawRect(paperColors[index % paperColors.size], center, paper)
                    // 뒷면은 살짝 어둡고 기울수록 그늘이 져, 흰 띠 색 조각도 밝은 무대에서 보인다(iOS).
                    drawRect(Black.copy(alpha = (if (cos(piece.phase) < 0) .14f else .02f) + (1 - facing) * .16f),
                        center, paper)
                }
            }
        }
        val image = Modifier.padding(bottom = if (asset == null) maxHeight * .3f else 14.dp).graphicsLayer {
            translationY = (1f - rise.value) * (if (asset == null) 40.dp.toPx() else size.height * 1.05f)
        }
        if (asset != null) {
            val painter = painterResource(asset)
            val layout = medalLayouts[entry?.belt?.name ?: profileBelt]
            Image(painter, null, image.heightIn(max = (maxHeight - 30.dp).coerceIn(0.dp, 400.dp)).aspectRatio(painter.intrinsicSize.width / painter.intrinsicSize.height)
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

    }
}

private val paperColors = BELT_RANK_LIST.map { it.beltBodyColor() }

private class Paper(var x: Float, var y: Float, var vx: Float, var vy: Float, var phase: Float, val mass: Float) {
    fun advance(dt: Float) {
        phase += 2.6f * dt
        val drag = (5.5f / mass) * (.62f + .38f * abs(cos(phase))) * (1 + .22f * cos(2 * phase))
        vx += (175 * sin(phase) - drag * vx) * dt
        vy += (380 - drag * vy) * dt
        x += vx * dt
        y += vy * dt
    }

    /** Pieces leaving the bottom fall again from above so the confetti never runs out (iOS). */
    fun recycle(width: Float, bottom: Float) {
        if (x < -20) x = width + 20 else if (x > width + 20) x = -20f
        if (y <= bottom) return
        x = Random.nextFloat() * width
        y = -(12 + Random.nextFloat() * 78)
        vx = Random.nextFloat() * 16 - 8
        vy = 380 / (5.5f / mass)
        phase = Random.nextFloat() * 6.283f
    }
}

private fun burst(width: Float, height: Float): List<Paper> {
    val random = Random(71)
    val scale = max(1f, height / 320)
    return List(40) {
        val angle = random.nextFloat() * 6.283f
        val speed = (260 + random.nextFloat() * 740) * scale
        Paper(width / 2 + random.nextFloat() * 32 - 16, height * .42f + random.nextFloat() * 60 - 30,
            cos(angle) * speed, sin(angle) * speed - 190 * scale, angle, .75f + random.nextFloat() * .55f)
    }
}
