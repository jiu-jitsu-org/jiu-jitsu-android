package kr.bjj_oss.profile.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.model.BeltPromotion
import kr.bjj_oss.ui.theme.Black
import kr.bjj_oss.ui.theme.CoolGray300
import kr.bjj_oss.ui.theme.Red500
import kr.bjj_oss.ui.theme.TrueWhite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

internal const val PromotionEnd = 5f
internal val BeltPromotion.burstTime get() = when {
    !rankChanged -> 1.55f
    stripes > 0 -> 1.7f
    else -> 1.3f
}

private fun phase(t: Float, start: Float, duration: Float) = ((t - start) / duration).coerceIn(0f, 1f)
private fun smooth(t: Float) = (1f - cos(PI.toFloat() * t)) / 2f
private val BELT_RANK.ringColor get() = if (this is BELT_RANK.WHITE) TrueWhite else beltBodyColor()
private val BELT_RANK.barColor get() = if (this is BELT_RANK.BLACK) Red500 else Black

internal fun promotionScale(t: Float, burst: Float): Float {
    val crouch = phase(t, 0f, .14f)
    val rise = phase(t, .14f, .86f)
    val entrance = 1f - .06f * crouch + .06f * rise + .14f * sin(PI.toFloat() * rise)
    return entrance + .05f * sin(PI.toFloat() * phase(t, burst, .58f))
}

internal fun DrawScope.drawPromotionRing(p: BeltPromotion, t: Float) {
    val width = size.minDimension * (7f / 112f)
    val radius = (size.minDimension - width) / 2f
    if (radius <= 0f) return
    val sweep = if (p.rankChanged) smooth(phase(t, .25f, 1f)) else 0f
    val burst = phase(t, p.burstTime, .8f)
    if (burst > 0f && burst < 1f) {
        drawCircle(p.rank.ringColor, radius * (1f + .28f * burst),
            alpha = (1f - burst) * .8f, style = Stroke(width))
    }
    val turn = if (t < 1f) -720f + 726f * smooth(t)
        else 6f * exp(-(t - 1f) / .11f) * cos((t - 1f) * (2f * PI.toFloat() / .36f))
    rotate(turn) {
        val halo = lerp(if (p.previousRank is BELT_RANK.WHITE) CoolGray300 else TrueWhite,
            if (p.rank is BELT_RANK.WHITE) CoolGray300 else TrueWhite, sweep)
        drawCircle(halo, radius - width / 14f, alpha = .6f, style = Stroke(width * 2f))
        drawCircle(p.previousRank.ringColor, radius, style = Stroke(width))
        fun arc(color: Color, start: Float, degrees: Float, r: Float = radius, w: Float = width, alpha: Float = 1f) {
            if (w > 0f && degrees > 0f) drawArc(color, start, degrees, false,
                topLeft = center - Offset(r, r), size = Size(r * 2f, r * 2f), alpha = alpha, style = Stroke(w))
        }
        arc(p.rank.ringColor, -90f, 360f * sweep)
        // The belt bar is centered 135 degrees clockwise from twelve o'clock.
        arc(p.previousRank.barColor, 23f, 44f)
        arc(p.rank.barColor, 23f, (sweep * 360f - 113f).coerceIn(0f, 44f))
        val oldMarks = p.rankChanged && t < 1.25f
        val count = if (oldMarks) p.previousStripes else p.stripes
        val grow = smooth(phase(t, if (p.rankChanged) 1.25f else 1.15f, .45f))
        val alpha = if (oldMarks) 1f - smooth(phase(t, .3f, .3f)) else 1f
        val markDegrees = (width / 2f) / radius * (180f / PI.toFloat())
        repeat(count) { i ->
            val existing = oldMarks || (!p.rankChanged && i < p.previousStripes)
            val filled = width * if (existing) 1f else grow
            val middle = 45f + (i - (count - 1) / 2f) * markDegrees * 2.4f
            arc(TrueWhite, middle - markDegrees / 2f, markDegrees, radius + (width - filled) / 2f, filled, alpha)
        }
    }
}

private data class Paper(val dx: Float, val dy: Float, val spin: Float, val size: Float)
private val pieces = Random(278).let { random ->
    List(64) {
        val angle = random.nextFloat() * PI.toFloat() * 2f
        val speed = .35f + random.nextFloat() * .9f
        Paper(cos(angle) * speed, sin(angle) * speed - .4f,
            (random.nextFloat() - .5f) * 420f, 6f + random.nextFloat() * 3f)
    }
}

internal fun DrawScope.drawPromotionConfetti(origin: Offset, color: Color, elapsed: Float) {
    if (elapsed <= 0f || elapsed >= 3.2f) return
    val distance = size.minDimension * .55f * (1f - exp(-4f * elapsed))
    val fall = size.height * .22f * elapsed * elapsed
    pieces.forEachIndexed { index, paper ->
        val point = origin + Offset(paper.dx * distance, paper.dy * distance + fall)
        val w = paper.size.dp.toPx()
        val h = w * 1.45f * abs(cos(index + elapsed * 7f)).coerceAtLeast(.14f)
        val tint = when (index % 3) { 0 -> color; 1 -> TrueWhite; else -> color.copy(alpha = .45f) }
        rotate(index * 13f + elapsed * paper.spin, point) {
            drawRect(tint, point - Offset(w / 2f, h / 2f), Size(w, h))
        }
    }
}
