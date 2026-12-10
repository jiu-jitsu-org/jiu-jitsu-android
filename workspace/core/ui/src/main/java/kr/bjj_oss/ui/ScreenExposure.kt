package kr.bjj_oss.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * Cancels a pending impression when the visible destination or its lifecycle changes.
 *
 * 같은 화면을 다시 남기는 건 앱이 멈췄다(ON_STOP) 돌아온 때뿐이다(`from=resume`, iOS와 같음).
 * 권한 창 · 공유 시트 · 계정 선택 창처럼 잠깐 가렸다 닫히는 창(ON_PAUSE만)은 화면 기록이 아니다.
 * [logResume]이 false면 멈췄다 돌아와도 남기지 않는다 — 사진 선택기 · 카메라처럼 이 화면이 직접 다른 앱 화면을 띄우는 곳.
 */
@Composable
fun ScreenExposure(
    screen: String?,
    section: String? = null,
    screenClass: String = "native",
    from: String? = null,
    identity: Any? = null,
    logResume: Boolean = true,
    onVisible: (Map<String, String>) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val report by rememberUpdatedState(onVisible)
    val resumeAllowed by rememberUpdatedState(logResume)
    val stops = rememberStopCount(lifecycle)
    LaunchedEffect(lifecycle, screen, screenClass, section, from, identity) {
        if (screen == null) return@LaunchedEffect
        var reportedAt: Int? = null
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(500)
            val resumed = reportedAt != null
            if (resumed && (!resumeAllowed || stops.intValue == reportedAt)) {
                reportedAt = stops.intValue
                return@repeatOnLifecycle
            }
            report(buildMap {
                put("screen_name", screen)
                put("screen_class", screenClass)
                section?.let { put("section", it) }
                if (resumed) put("from", "resume") else from?.let { put("from", it) }
            })
            reportedAt = stops.intValue
        }
    }
}

/** [lifecycle]이 받은 ON_STOP 수. 화면이 보이는 동안 앱이 백그라운드에 다녀왔는지 가를 때 쓴다. */
@Composable
fun rememberStopCount(lifecycle: Lifecycle): IntState {
    val count = remember(lifecycle) { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) count.intValue++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return count
}
