package kr.bjj_oss.setting

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kr.bjj_oss.setting.components.*
import kr.bjj_oss.setting.viewmodel.*
import kr.bjj_oss.ui.state.authFailureNotice

/** Hosts effects above MY and its detail entries, including writes completed after Back. */
@Composable
fun SettingsHost(
    account: SettingViewModel, notifications: NotificationViewModel, padding: PaddingValues,
    onGuestHome: () -> Unit, onDeviceGranted: () -> Unit,
    content: @Composable (deviceEnabled: Boolean?, enableDevice: () -> Unit) -> Unit,
) {
    val state by account.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val history = remember(context) { context.getSharedPreferences("push_permission", Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    var competitionRequest by rememberSaveable { mutableStateOf(false) }
    var competitionDialog by rememberSaveable { mutableStateOf(false) }
    var completed by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<AccountEffect.Message?>(null) }
    var sequence by remember { mutableIntStateOf(0) }
    val showToast: (Int) -> Unit = { toast = AccountEffect.Message(it); sequence++ }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = notifications.canDisplay()
        notifications.recordPermissionResult(granted, enabled = allowed == true, competition = competitionRequest)
        if (granted) onDeviceGranted()
        if (competitionRequest && allowed == false) competitionDialog = true
        competitionRequest = false
    }
    val systemSettings = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    val enable: (Boolean) -> Unit = { competition ->
        allowed = notifications.canDisplay()
        if (allowed == false) {
            if (Build.VERSION.SDK_INT >= 33 && !history.getBoolean("requested", false) &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                history.edit().putBoolean("requested", true).apply()
                competitionRequest = competition
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (competition) competitionDialog = true else systemSettings()
        }
    }
    LifecycleResumeEffect(Unit) {
        allowed = notifications.canDisplay()
        onPauseOrDispose {}
    }
    val enableLatest by rememberUpdatedState(enable)
    val guestHome by rememberUpdatedState(onGuestHome)
    LaunchedEffect(notifications) {
        notifications.effects.collect {
            when (it) {
                is NoticeEffect.SaveFailed -> {
                    if (it.screenOpen) {
                        // 알림 화면에서는 회원 탈퇴와 같은 공통 매핑으로 연결 오류와 시간 초과를 구분한다.
                        val notice = it.error.authFailureNotice()
                        toast = AccountEffect.Message(notice.messageRes, notice.serverMessage)
                        sequence++
                    } else {
                        // 다른 화면에서는 어떤 작업이 실패했는지 알 수 있도록 알림 저장을 명시한다.
                        showToast(R.string.settings_save_failed)
                    }
                }
                NoticeEffect.CompetitionEnabled -> if (account.uiState.value.isLoggedIn == true) enableLatest(true)
            }
        }
    }
    LaunchedEffect(account) {
        account.effects.collect {
            when (it) {
                is AccountEffect.Message -> { toast = it; sequence++ }
                is AccountEffect.GuestHome -> {
                    guestHome()
                    if (it.withdrawn) completed = true else showToast(R.string.settings_logged_out)
                }
            }
        }
    }
    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn == true) completed = false
        if (state.isLoggedIn == false) { competitionDialog = false; competitionRequest = false }
    }
    LaunchedEffect(sequence) { if (toast != null) { delay(2000); toast = null } }
    Box(Modifier.fillMaxSize()) {
        content(allowed) { enable(false) }
        toast?.let { SettingsToast(it.text, padding, serverMessage = it.serverMessage, onDismiss = { toast = null }) }
    }
    // 로그아웃도 서버 · 기기 알림 토큰 정리가 끝날 때까지 걸릴 수 있어 탈퇴와 같은 덮개로 조작과 뒤로가기를 막는다.
    if (state.isWithdrawing || state.isLoggingOut) Dialog(onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SettingsDim()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
    }
    if (completed && state.isLoggedIn == false) SettingsDialog(R.string.settings_withdraw_complete,
        R.string.settings_withdraw_complete_hint, R.string.settings_ok, { completed = false })
    if (competitionDialog && state.isLoggedIn == true) SettingsDialog(R.string.settings_device_off, R.string.settings_competition_device_off_hint,
        R.string.settings_system_settings, {
            competitionDialog = false
            notifications.recordSettingsPrompt(openSettings = true)
            systemSettings()
        },
        R.string.settings_later, {
            competitionDialog = false
            notifications.recordSettingsPrompt(openSettings = false)
        })
}

@Composable
fun MemberSettingsDetail(model: SettingViewModel, onGuest: () -> Unit, content: @Composable () -> Unit) {
    val state by model.uiState.collectAsStateWithLifecycle()
    when (state.isLoggedIn) {
        true -> content()
        false -> LaunchedEffect(Unit) { onGuest() }
        null -> Unit
    }
}
