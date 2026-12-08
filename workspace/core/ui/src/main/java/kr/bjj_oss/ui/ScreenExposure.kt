package kr.bjj_oss.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Cancels a pending impression when the visible destination or its lifecycle changes. */
@Composable
fun ScreenExposure(
    screen: String?,
    section: String? = null,
    screenClass: String = "native",
    from: String? = null,
    identity: Any? = null,
    onVisible: (Map<String, String>) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val report by rememberUpdatedState(onVisible)
    LaunchedEffect(lifecycle, screen, screenClass, section, from, identity) {
        var reported = false
        if (screen != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(500)
            report(buildMap {
                put("screen_name", screen)
                put("screen_class", screenClass)
                section?.let { put("section", it) }
                if (reported) put("from", "resume") else from?.let { put("from", it) }
            })
            reported = true
        }
    }
}
