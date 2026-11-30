package kr.bjj_oss.web

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

private fun random(min: Float, max: Float) = min + Random.nextFloat() * (max - min)

private class ShakaParticle(reduceMotion: Boolean) {
    val image = Random.nextInt(5)
    private val angle = Math.toRadians(random(-243f, 63f).toDouble())
    private val speed = if (reduceMotion) 0f else random(5f, 21f)
    private var vx = cos(angle).toFloat() * speed
    private var vy = sin(angle).toFloat() * speed * .75f
    var x = random(-8f, 8f)
    var y = random(-5f, 5f)
    val size = random(18f, 34f)
    val mirror = Random.nextBoolean()
    var rotation = random(-.4f, .4f)
    private val spin = random(-.125f, .125f)
    private var wait = random(0f, 6f)
    private val lifetime = random(60f, 90f)
    private var age = 0f
    val progress get() = age / lifetime

    fun step(f: Float) {
        if (wait > 0) { wait -= f; return }
        age += f
        val damping = .93f.pow(f)
        vx *= damping
        vy = vy * damping + .32f * f
        x += vx * f
        y += vy * f
        rotation += spin * f
    }
}

@Composable
internal fun WebPullParticles(burst: Int, modifier: Modifier, onFinished: (Int) -> Unit) {
    if (burst == 0) return
    val images = listOf(
        ImageBitmap.imageResource(R.drawable.ptr_shaka_burst_white),
        ImageBitmap.imageResource(R.drawable.ptr_shaka_burst_blue),
        ImageBitmap.imageResource(R.drawable.ptr_shaka_burst_purple),
        ImageBitmap.imageResource(R.drawable.ptr_shaka_burst_brown),
        ImageBitmap.imageResource(R.drawable.ptr_shaka_burst_black),
    )
    val particles = remember(burst) {
        val reduced = !ValueAnimator.areAnimatorsEnabled()
        List(if (reduced) 4 else 12) { ShakaParticle(reduced) }
    }
    var frame by remember(burst) { mutableIntStateOf(0) }
    LaunchedEffect(particles) {
        var previous = withFrameNanos { it }
        while (particles.any { it.progress < 1f }) {
            withFrameNanos { now ->
                val f = ((now - previous) * (60f / 1_000_000_000f)).coerceIn(0f, 3f)
                previous = now
                particles.forEach { it.step(f) }
                frame++
            }
        }
        onFinished(burst)
    }
    Canvas(modifier.clipToBounds()) {
        if (frame == 0) return@Canvas
        particles.forEach { p ->
            val u = p.progress
            if (u <= 0f || u >= 1f) return@forEach
            val pop = when {
                u < .08f -> .3f + u / .08f
                u < .20f -> 1.3f - (u - .08f) / .12f * .3f
                else -> 1f
            }
            val bitmap = images[p.image]
            val w = p.size.dp.toPx() * pop * 1.25f
            val h = w * bitmap.height / bitmap.width
            val center = Offset(size.width / 2 + p.x.dp.toPx(), (40f + p.y).dp.toPx())
            withTransform({
                translate(center.x, center.y)
                rotate(Math.toDegrees(p.rotation.toDouble()).toFloat(), Offset.Zero)
                if (p.mirror) scale(-1f, 1f, Offset.Zero)
            }) {
                drawImage(bitmap, dstOffset = IntOffset((-w / 2).roundToInt(), (-h / 2).roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    alpha = ((1f - u) / .45f).coerceAtMost(1f))
            }
        }
    }
}
