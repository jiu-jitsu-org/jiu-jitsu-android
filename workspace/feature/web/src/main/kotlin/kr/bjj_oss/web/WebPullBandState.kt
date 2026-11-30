package kr.bjj_oss.web

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val RefreshHeight = 80f
private val bandEasing = CubicBezierEasing(.42f, 0f, .58f, 1f)
internal enum class BandContent { Pull, Loading, Success }

/** One instance per retained WebView. Window geometry never owns a reload or a success timer. */
internal class WebPullBandState(private val scope: CoroutineScope) {
    var height by mutableFloatStateOf(0f); private set
    var content by mutableStateOf(BandContent.Pull); private set
    var busy by mutableStateOf(false); private set
    var phrase by mutableStateOf(""); private set
    var startFraction by mutableFloatStateOf(.5f); private set
    var burst by mutableIntStateOf(0); private set
    private var nextBurst = 0
    private var settling: Job? = null
    private var tracking = false

    fun drag(rawDp: Float, viewportDp: Float, xFraction: Float, phrases: Array<String>, haptic: () -> Unit) {
        if (busy || viewportDp <= 0f) return
        if (!tracking && rawDp > 0f) {
            tracking = true
            phrase = phrases.random()
            startFraction = xFraction.coerceIn(0f, 1f)
        }
        // A viewport-relative rubber band. The trigger is measured after resistance.
        val resisted = .55f * rawDp
        val next = (resisted * viewportDp / (viewportDp + resisted)).coerceIn(0f, 192f)
        if (height < RefreshHeight && next >= RefreshHeight) haptic()
        height = next
    }

    fun release(cancelled: Boolean, detail: Boolean, stillEligible: () -> Boolean, reload: ((Boolean) -> Unit) -> Unit) {
        if (!tracking || busy) return
        tracking = false
        busy = true
        if (cancelled || height < RefreshHeight || !stillEligible()) {
            close()
            return
        }
        content = BandContent.Loading
        burst = ++nextBurst
        settle(RefreshHeight)
        scope.launch {
            if (detail) delay(350)
            if (stillEligible()) reload(::finished) else finished(false)
        }
    }

    fun burstFinished(id: Int) {
        if (burst == id) burst = 0
    }

    private fun finished(success: Boolean) {
        if (!success) { close(); return }
        content = BandContent.Success
        scope.launch {
            delay(800)
            close()
        }
    }

    private fun close() = settle(0f) {
        content = BandContent.Pull
        busy = false
    }

    private fun settle(target: Float, done: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(height, target, animationSpec = tween(300, easing = bandEasing)) { value, _ -> height = value }
            height = target
            done()
        }
    }
}
