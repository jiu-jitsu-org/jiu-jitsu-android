package kr.bjj_oss.setting.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kr.bjj_oss.setting.R
import kotlin.math.abs

@Composable
internal fun BoxScope.SettingsToast(text: Int, padding: PaddingValues, action: Int? = null,
                                    onAction: () -> Unit = {}, onDismiss: () -> Unit = {}, serverMessage: String? = null) {
    val success = text == R.string.settings_logged_out
    val info = text == R.string.settings_inquiry_copied
    Row(Modifier.align(Alignment.BottomCenter).padding(padding).padding(24.dp).widthIn(max = 600.dp).fillMaxWidth()
        .background(colorResource(R.color.settings_toast_background), RoundedCornerShape(20.dp))
        .semantics { liveRegion = LiveRegionMode.Polite }
        .pointerInput(text) {
            var dx = 0f
            var dy = 0f
            detectDragGestures(onDragStart = { dx = 0f; dy = 0f },
                onDragEnd = { if (abs(dx) > 32.dp.toPx() || dy > 32.dp.toPx()) onDismiss() }) { change, drag ->
                change.consume()
                dx += drag.x
                dy += drag.y
            }
        }.heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (success) Icons.Default.CheckCircle else if (info) Icons.Default.Info else Icons.Default.Error,
            null, Modifier.size(20.dp), tint = colorResource(when {
                success -> R.color.settings_toast_action
                info -> R.color.settings_toast_info
                else -> R.color.settings_toast_error
            }))
        Text(serverMessage ?: stringResource(text), Modifier.weight(1f), color = colorResource(R.color.settings_on_accent), style = labelStyle(14))
        if (action != null) Text(stringResource(action), Modifier.clickable(role = Role.Button, onClick = onAction).padding(6.dp),
            color = colorResource(R.color.settings_toast_action), style = labelStyle(12, true))
    }
}
