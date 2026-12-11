package kr.bjj_oss.setting

import android.content.*
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kr.bjj_oss.setting.screen.SettingScreen
import kr.bjj_oss.setting.viewmodel.SettingViewModel

@Composable
fun SettingRoute(
    versionName: String, versionCode: Int, supportAddress: String?, model: SettingViewModel,
    onBack: () -> Unit, onLogin: () -> Unit, onNotifications: () -> Unit, onBlocked: () -> Unit,
    onAnalytics: () -> Unit, onDocument: (SettingDocument) -> Unit, onUpdate: () -> Unit,
    padding: PaddingValues = PaddingValues(),
) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var openingMail by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { openingMail = false }
    LifecycleResumeEffect(model, versionName) {
        model.entered(versionName)
        onPauseOrDispose {}
    }
    val inquiry: (() -> Unit)? = supportAddress?.takeIf(String::isNotBlank)?.let { address ->
        {
            if (!openingMail) {
                val body = buildString {
                    append("\n\n\n-----\n")
                    append(context.getString(R.string.settings_mail_info, versionName, versionCode, Build.VERSION.RELEASE, Build.MODEL.ifBlank { "unknown" }))
                    if (state.isLoggedIn == true) state.userId?.let { append("\n" + context.getString(R.string.settings_mail_member, it)) }
                    model.recentError?.let { (code, timestamp) ->
                        val time = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(timestamp))
                        append("\n" + context.getString(R.string.settings_mail_error, code, time))
                    }
                }
                val subject = context.getString(R.string.settings_inquiry_subject)
                val uri = Uri.parse("mailto:" + Uri.encode(address, "@") + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body))
                val result = try {
                    openingMail = true
                    launcher.launch(Intent(Intent.ACTION_SENDTO, uri).putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
                        .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body))
                    "opened"
                } catch (_: ActivityNotFoundException) {
                    openingMail = false
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", address))
                    model.notify(R.string.settings_inquiry_copied)
                    "copied"
                }
                model.analytics.record("support_contact", mapOf("from" to "settings", "result" to result))
            }
        }
    }
    SettingScreen(
        state,
        versionName,
        padding,
        onBack,
        { if (model.uiState.value.isLoggedIn == true) onNotifications() },
        { if (model.uiState.value.isLoggedIn == true) onBlocked() },
        onAnalytics,
        onDocument,
        inquiry,
        onUpdate,
        onLogin,
        model::logout,
        model::withdraw
    )
}
