package kr.bjj_oss.setting

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.*
import kotlinx.serialization.Serializable
import kr.bjj_oss.setting.components.SettingsToast
import kr.bjj_oss.setting.screen.NotificationScreen
import kr.bjj_oss.setting.viewmodel.NotificationViewModel

@Serializable data object NotificationDestination

@Composable
fun NotificationRoute(
    model: NotificationViewModel, allowed: Boolean?, onEnable: () -> Unit,
    onBack: () -> Unit, padding: PaddingValues = PaddingValues(),
) {
    val setting by model.setting.collectAsStateWithLifecycle()
    val failed by model.failed.collectAsStateWithLifecycle()
    var showFailure by remember(failed) { mutableStateOf(failed) }
    LaunchedEffect(failed) { if (failed) { kotlinx.coroutines.delay(5000); showFailure = false } }
    DisposableEffect(model) { model.enter(); onDispose { model.leave() } }
    LifecycleResumeEffect(model) { model.refreshIfNeeded(); onPauseOrDispose {} }
    Box(Modifier.fillMaxSize()) {
        NotificationScreen(setting, allowed, onEnable, model::change, padding, onBack,
            onRetry = if (failed && !showFailure) model::refresh else null)
        if (showFailure) SettingsToast(R.string.settings_fetch_failed, padding, R.string.settings_retry, model::refresh,
            onDismiss = { showFailure = false })
    }
}
