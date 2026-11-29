package kr.bjj_oss.profile.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// iOS 명세의 response를 질량 1인 스프링의 강성 (2π/response)²으로 환산한 값이다.
private val spreadSpring = spring<Float>(0.78f, 157.91f, 0.001f)
private val flipSpring = spring<Float>(0.75f, 130.51f, 0.1f)
private fun hintSpring(lift: Boolean, threshold: Float) =
    if (lift) spring(0.50f, 322.27f, threshold) else spring(0.70f, 194.96f, threshold)

internal class FavoriteStyleMotion(open: Boolean) {
    val spread = List(3) { Animatable(if (open) 1f else 0f) }
    val angle = List(3) { Animatable(if (open) 0f else 180f) }
    val lift = Animatable(0f)

    /** 한 탭을 기준으로 이동은 오른쪽부터, 플립은 왼쪽부터 예약한다. 방향이 바뀌면 이전 지연 작업도 함께 취소된다. */
    suspend fun position(open: Boolean, animate: Boolean) = coroutineScope {
        val targetSpread = if (open) 1f else 0f
        val targetAngle = if (open) 0f else 180f
        launch {
            if (animate) lift.animateTo(0f, spreadSpring) else lift.snapTo(0f)
        }
        for (index in spread.indices) {
            launch {
                if (animate) {
                    delay((2 - index) * 50L)
                    spread[index].animateTo(targetSpread, spreadSpring)
                } else spread[index].snapTo(targetSpread)
            }
            launch {
                if (animate) {
                    delay(100L + index * 100L)
                    angle[index].animateTo(targetAngle, flipSpring)
                } else angle[index].snapTo(targetAngle)
            }
        }
    }

    /** 맨 위 카드의 들림과 Y축 회전을 동시에 움직인다. 132도에서는 뒷면이 계속 보인다. */
    suspend fun hint(raise: Boolean) = coroutineScope {
        launch { lift.animateTo(if (raise) 1f else 0f, hintSpring(raise, 0.001f)) }
        angle.last().animateTo(if (raise) 132f else 180f, hintSpring(raise, 0.1f))
    }
}

private class DeckTarget(var open: Boolean, var hintStarted: Boolean = false)

@Composable
internal fun rememberFavoriteStyleMotion(
    isOpen: Boolean,
    allEmpty: Boolean,
    motionEnabled: Boolean,
    hintsEnabled: Boolean,
): FavoriteStyleMotion {
    val showsOpen = isOpen || allEmpty
    val motion = remember { FavoriteStyleMotion(showsOpen) }
    val previous = remember { DeckTarget(isOpen) }

    // 사용자 열림 상태가 바뀔 때만 전환을 재생한다. 데이터 도착이나 모션 설정 변경은 즉시 반영한다.
    LaunchedEffect(isOpen, allEmpty, motionEnabled) {
        val tapped = previous.open != isOpen
        previous.open = isOpen
        motion.position(showsOpen, animate = tapped && motionEnabled && !allEmpty)
    }
    LaunchedEffect(showsOpen, motionEnabled, hintsEnabled) {
        if (showsOpen || !motionEnabled) {
            previous.hintStarted = false
            return@LaunchedEffect
        }
        if (!hintsEnabled) {
            // 진행 중이던 힌트만 복귀시킨다. 일반 닫기에서는 position이 예약한 카드별 플립을 유지한다.
            if (previous.hintStarted) {
                previous.hintStarted = false
                motion.hint(false)
            }
            return@LaunchedEffect
        }
        delay(900)
        previous.hintStarted = true
        while (true) {
            // 380ms 유지와 4초 간격은 각각 목표 자세를 지정한 순간부터 센다. 스프링 정착 시간은 더하지 않는다.
            val raise = launch { motion.hint(true) }
            delay(380)
            raise.cancel()
            val lower = launch { motion.hint(false) }
            delay(4000)
            lower.cancel()
        }
    }
    return motion
}
