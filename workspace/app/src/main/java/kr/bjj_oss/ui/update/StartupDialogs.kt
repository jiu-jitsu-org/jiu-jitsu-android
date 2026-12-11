package kr.bjj_oss.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import kr.bjj_oss.BuildConfig
import kr.bjj_oss.R

/** Opens the app's store page (same address as Settings > update). */
internal fun Context.openAppStore() {
    val url = BuildConfig.SETTINGS_STORE_URL
    if (url.isBlank()) return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
    }
}

/**
 * Startup prompts close only through their buttons. Outside taps are ignored and the system back
 * gesture reaches [onBack], because a Compose dialog consumes back before the Activity does.
 */
@Composable
private fun StartupAlert(
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    @StringRes dismiss: Int? = null,
    onDismiss: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onBack,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = dismiss?.let { { TextButton(onClick = onDismiss) { Text(stringResource(it)) } } },
    )
}

/** Back leaves the prompt in place and sends the task to the background, like the Android 12+ root back. */
@Composable
internal fun ConnectionFailedDialog(onRetry: () -> Unit, onBack: () -> Unit) = StartupAlert(
    title = R.string.startup_connection_failed_title,
    message = R.string.startup_connection_failed_message,
    confirm = R.string.splash_retry,
    onConfirm = onRetry,
    onBack = onBack,
)

@Composable
internal fun RecommendedUpdateDialog(onUpdate: () -> Unit, onLater: () -> Unit, onBack: () -> Unit) = StartupAlert(
    title = R.string.update_recommended_title,
    message = R.string.update_recommended_message,
    confirm = R.string.update_action,
    onConfirm = onUpdate,
    onBack = onBack,
    dismiss = R.string.update_later,
    onDismiss = onLater,
)

/** Cannot be dismissed. Back closes the app; reopening shows the same prompt. */
@Composable
internal fun RequiredUpdateDialog(onUpdate: () -> Unit, onBack: () -> Unit) = StartupAlert(
    title = R.string.update_required_title,
    message = R.string.update_required_message,
    confirm = R.string.update_action,
    onConfirm = onUpdate,
    onBack = onBack,
)
