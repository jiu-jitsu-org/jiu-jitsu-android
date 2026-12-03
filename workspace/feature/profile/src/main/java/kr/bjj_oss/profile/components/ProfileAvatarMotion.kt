package kr.bjj_oss.profile.components

import android.os.SystemClock
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kr.bjj_oss.profile.model.ProfileUiState
import kr.bjj_oss.ui.belt.rememberBeltMotionEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal val AvatarEaseInOut = CubicBezierEasing(.42f, 0f, .58f, 1f)
private const val DurationMs = 1400L
private const val ResetMs = 16L

internal data class AvatarFrame(val angle: Float = 0f, val scale: Float = 1f)

internal fun avatarFrameAt(elapsedMs: Long, replay: Boolean): AvatarFrame {
    val t = elapsedMs.coerceAtLeast(0L)
    if (t >= DurationMs) return AvatarFrame()
    if (t >= 1000) {
        val d = t - 1000
        val decay = exp(-d / 110.0)
        return AvatarFrame(
            (6 * decay * cos(2 * PI * d / 360)).toFloat(),
            (1 - .05 * decay * sin(2 * PI * d / 300)).toFloat(),
        )
    }
    val angle = -720 + 726 * (1 - cos(PI * t / 1000)) / 2
    val scale = when {
        replay -> 1 + .12 * sin(PI * t / 1000)
        t < 140 -> 1 - .06 * sin(PI / 2 * t / 140)
        else -> {
            val p = (t - 140) / 860.0
            .94 + .14 * sin(PI * p) + .06 * p
        }
    }
    return AvatarFrame(angle.toFloat(), scale.toFloat())
}

internal class AvatarMotion(val frame: State<AvatarFrame>, val replay: () -> Unit)

@Composable
internal fun rememberAvatarMotion(state: ProfileUiState, active: Boolean): AvatarMotion {
    return rememberAvatarMotion(
        rank = state.community?.beltRank?.name,
        active = active,
        autoPlay = !state.isGuest && !state.saving && state.beltPromotion == null,
        profileLoaded = state.community != null,
        promotionDismissals = state.promotionDismissals,
    )
}

@Composable
internal fun rememberAvatarMotion(
    rank: String?,
    active: Boolean = true,
    autoPlay: Boolean = true,
    profileLoaded: Boolean = true,
    promotionDismissals: Int = 0,
): AvatarMotion {
    val enabled by rememberBeltMotionEnabled()
    // Keep the clock outside the lazy item. A restored or resized window samples the same timeline.
    var started by rememberSaveable { mutableLongStateOf(-1L) }
    var isReplay by rememberSaveable { mutableStateOf(false) }
    var playedRank by rememberSaveable { mutableStateOf<String?>(null) }
    var seenPromotion by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(active, rank, autoPlay, profileLoaded, promotionDismissals) {
        if (rank == null && profileLoaded) playedRank = null
        if (active && autoPlay && rank != null &&
            (rank != playedRank || seenPromotion != promotionDismissals)
        ) {
            playedRank = rank
            seenPromotion = promotionDismissals
            if (enabled) {
                isReplay = false
                started = SystemClock.uptimeMillis()
            }
        }
    }
    val frame = remember { mutableStateOf(AvatarFrame()) }
    LaunchedEffect(started, active, enabled) {
        if (!enabled || started > SystemClock.uptimeMillis()) started = -1L
        if (started < 0 || !active || !enabled) {
            frame.value = AvatarFrame()
            return@LaunchedEffect
        }
        var elapsed = SystemClock.uptimeMillis() - started - ResetMs
        frame.value = avatarFrameAt(elapsed, isReplay)
        while (elapsed < DurationMs) {
            withFrameMillis {
                elapsed = SystemClock.uptimeMillis() - started - ResetMs
                frame.value = avatarFrameAt(elapsed, isReplay)
            }
        }
    }
    return AvatarMotion(frame) {
        val now = SystemClock.uptimeMillis()
        if (active && enabled && (started < 0 || now - started >= DurationMs)) {
            isReplay = true
            started = now
        }
    }
}
