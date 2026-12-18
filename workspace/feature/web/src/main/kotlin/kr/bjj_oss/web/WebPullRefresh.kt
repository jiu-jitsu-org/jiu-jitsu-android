package kr.bjj_oss.web

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kr.bjj_oss.ui.belt.BeltFold
import kr.bjj_oss.ui.belt.LocalBeltFold
import kr.bjj_oss.webview.WebPageView
import kr.bjj_oss.webview.WebPullListener
import kr.bjj_oss.webview.WebViewPage
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

private val bandBlue = Color(0xFFE6F5FF)
private val editorPath = Regex("/community/[^/]+/edit")

internal fun isEditor(url: String): Boolean {
    val path = Uri.parse(url).path.orEmpty().trimEnd('/')
    return path == "/community/write" || editorPath.matches(path)
}

// Coordinates are local to this WebView. A single document spanning a tabletop crease
// opens at its top. A WebView hosted entirely below the crease has its own local top.
private fun refreshPane(bounds: IntRect, fold: BeltFold?, touchFraction: Float): IntRect {
    val full = IntRect(0, 0, bounds.width, bounds.height)
    if (fold == null || bounds.isEmpty) return full
    val hinge = fold.boundsInWindow.translate(-bounds.left, -bounds.top)
    if (fold.horizontal) {
        if (hinge.right > 0 && hinge.left < full.right && hinge.bottom > 0 && hinge.top < full.bottom) {
            return if (hinge.top > 0) full.copy(bottom = hinge.top)
            else full.copy(top = hinge.bottom.coerceAtMost(full.bottom))
        }
    } else if (hinge.bottom > 0 && hinge.top < full.bottom && hinge.right > 0 && hinge.left < full.right) {
        if (hinge.left <= 0) return full.copy(left = hinge.right.coerceAtMost(full.right))
        if (hinge.right >= full.right || full.width * touchFraction < hinge.center.x) {
            return full.copy(right = hinge.left)
        }
        return full.copy(left = hinge.right)
    }
    return full
}

@Composable
internal fun RefreshableWebPage(
    page: WebViewPage,
    visible: Boolean,
    enabled: Boolean,
    inputAllowed: Boolean,
    detail: Boolean,
    competition: Boolean,
    headerTint: Color?,
    headerOverlapPx: Int,
    onRefreshStarted: () -> Unit = {},
    overlay: @Composable (bandVisible: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(page) { WebPullBandState(scope) }
    val density = LocalDensity.current
    val fold = LocalBeltFold.current
    var bounds by remember { mutableStateOf(IntRect.Zero) }
    val phrases = stringArrayResource(if (competition) R.array.web_pull_competition else R.array.web_pull_feed)
    val currentPhrases by rememberUpdatedState(phrases)
    val refreshStarted by rememberUpdatedState(onRefreshStarted)
    val canStart by rememberUpdatedState(visible && enabled && inputAllowed && !isEditor(page.currentUrl))
    val listener = remember(page, density, detail) {
        object : WebPullListener {
            private var generation = 0L
            private var url = ""
            override fun canPull() = canStart && !state.busy && page.canReloadForPull

            override fun onPull(distance: Float, startX: Float) {
                generation = page.document.generation
                url = page.currentUrl
                state.drag(distance / density.density, bounds.height / density.density,
                    startX / bounds.width.coerceAtLeast(1), currentPhrases) {
                    page.view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }

            override fun onRelease(cancelled: Boolean) {
                state.release(cancelled, detail, {
                    canStart && page.canReloadForPull && page.document.generation == generation &&
                        page.currentUrl == url && !isEditor(page.view.url ?: url)
                }) { done -> refreshStarted(); page.reloadForPull(done) }
            }
        }
    }
    DisposableEffect(page, listener, canStart, fold, bounds.size) {
        if (canStart) page.setPullListener(listener)
        onDispose { page.setPullListener(null) }
    }

    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned {
        val origin = it.positionInWindow()
        bounds = IntRect(IntOffset(origin.x.roundToInt(), origin.y.roundToInt()), it.size)
    }) {
        WebPageView(page, visible, Modifier.fillMaxSize().offset { IntOffset(0, state.height.dp.roundToPx()) })
        if (state.height > 0f || state.burst > 0) {
            val pane = refreshPane(bounds, fold, state.startFraction)
            val tint = if (detail) null else headerTint
            Box(Modifier.offset { IntOffset(0, headerOverlapPx) }.fillMaxWidth().height(state.height.dp).background(tint ?: bandBlue))
            val placement = with(density) {
                Modifier.absoluteOffset { IntOffset(pane.left, maxOf(pane.top, headerOverlapPx)) }
                    .size(pane.width.toDp(), pane.height.toDp()).clipToBounds()
            }
            Box(placement) {
                if (state.height > 0f) PullBand(state, competition, tint != null || competition)
                WebPullParticles(state.burst, Modifier.fillMaxSize(), state::burstFinished)
            }
        }
        overlay(state.busy)
    }
}

private val overshoot = CubicBezierEasing(.3f, 1.6f, .4f, 1f)
private val easeOut = CubicBezierEasing(0f, 0f, .58f, 1f)
private val easeInOut = CubicBezierEasing(.42f, 0f, .58f, 1f)

@Composable
private fun PullBand(state: WebPullBandState, competition: Boolean, whiteHand: Boolean) {
    val pulling = state.content == BandContent.Pull
    val success = state.content == BandContent.Success
    val p = (state.height / RefreshHeight).coerceIn(0f, 1f)
    val armed = pulling && p >= 1f
    val text = when {
        success -> stringResource(if (competition) R.string.web_pull_competition_done else R.string.web_pull_feed_done)
        armed -> stringResource(R.string.web_pull_release)
        else -> state.phrase
    }
    val hand = remember { Animatable(0f) }
    val wave = remember { Animatable(0f) }
    LaunchedEffect(state.content) {
        hand.snapTo(0f)
        wave.snapTo(0f)
        if (state.content == BandContent.Loading) {
            hand.animateTo(1f, tween(168, easing = overshoot))
            hand.animateTo(0f, tween(252, easing = easeOut))
            while (isActive) {
                wave.animateTo(1f, tween(250, easing = easeInOut))
                wave.animateTo(0f, tween(250, easing = easeInOut))
                // Yield a frame even when the platform animation duration scale is zero.
                withFrameNanos { }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(state.height.dp).clipToBounds(), contentAlignment = Alignment.Center) {
        Row(Modifier.wrapContentHeight(unbounded = true).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (!success) {
                Image(painterResource(if (whiteHand) R.drawable.ptr_shaka_burst_white else R.drawable.ptr_shaka_icon),
                    contentDescription = null, modifier = Modifier.size(26.dp).graphicsLayer {
                        alpha = if (pulling) p else 1f
                        scaleX = if (pulling) .6f + .4f * p else 1f + .45f * hand.value
                        scaleY = scaleX
                        rotationZ = if (pulling) -20f + 20f * p else -18f * hand.value - 16f * wave.value
                    })
                Spacer(Modifier.width(10.dp))
            }
            Text(text, Modifier.graphicsLayer {
                alpha = if (pulling) ((80f * p - 24f) / 32f).coerceIn(0f, 1f) else 1f
            }, color = Color(0xFF0091FF), style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center, maxLines = if (LocalDensity.current.fontScale > 1f) Int.MAX_VALUE else 1)
        }
    }
}
