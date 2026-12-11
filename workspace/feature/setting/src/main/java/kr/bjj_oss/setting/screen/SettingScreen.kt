package kr.bjj_oss.setting.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import kr.bjj_oss.setting.R
import kr.bjj_oss.setting.SettingDocument
import kr.bjj_oss.setting.components.*
import kr.bjj_oss.setting.model.SettingUiState

@Composable
internal fun SettingScreen(
    state: SettingUiState, versionName: String, padding: PaddingValues, onBack: () -> Unit,
    onNotifications: () -> Unit, onBlocked: () -> Unit, onAnalytics: () -> Unit,
    onDocument: (SettingDocument) -> Unit, onInquiry: (() -> Unit)?, onUpdate: () -> Unit,
    onLogin: () -> Unit, onLogout: () -> Unit, onWithdraw: () -> Unit,
) {
    var confirm by rememberSaveable(state.isLoggedIn) { mutableStateOf<Int?>(null) }
    SettingsPage(R.string.settings_title, padding, onBack) {
        if (state.isLoggedIn == true) {
            SettingCard { SettingItem(stringResource(R.string.settings_notification), R.drawable.settings_bell, onNotifications) }
            SettingCard { SettingItem(stringResource(R.string.settings_blocked_users), R.drawable.settings_user_x, onBlocked) }
        }
        SettingCard { SettingItem(stringResource(R.string.settings_notices), R.drawable.settings_megaphone, { onDocument(SettingDocument.Notices) }) }
        SettingCard {
            SettingItem(stringResource(R.string.settings_terms), R.drawable.settings_file_text, { onDocument(SettingDocument.Terms) })
            SettingItem(stringResource(R.string.settings_privacy), R.drawable.settings_shield_check, { onDocument(SettingDocument.Privacy) })
            SettingItem(stringResource(R.string.settings_marketing_consent), R.drawable.settings_mail_check, { onDocument(SettingDocument.Marketing) })
            SettingItem(stringResource(R.string.settings_community_guidelines), R.drawable.settings_documents, { onDocument(SettingDocument.CommunityGuidelines) })
            SettingItem(stringResource(R.string.settings_analytics), R.drawable.settings_chart_pie, onAnalytics)
        }
        if (onInquiry != null) SettingCard { SettingItem(stringResource(R.string.settings_inquiry), R.drawable.settings_headset, onInquiry) }
        SettingCard {
            // 새 버전이 있으면 줄 전체가 스토어로 간다. 화살표 대신 버전 옆 작은 표시만 두어 다른 줄과 무게를 맞춘다.
            val update = state.updateAvailable
            SettingItem(stringResource(R.string.settings_version), R.drawable.settings_version,
                onClick = if (update) onUpdate else null, chevron = false,
                description = if (update) stringResource(R.string.settings_version_update_description, versionName) else null,
                clickLabel = if (update) stringResource(R.string.settings_version_update_action) else null) {
                Text(versionName, style = labelStyle(12), color = colorResource(R.color.settings_secondary_text))
                if (update) SettingCapsule(R.string.settings_update)
            }
        }
        if (state.isLoggedIn != null) SettingCard {
            if (state.isLoggedIn) {
                val provider = when (state.provider?.uppercase()) {
                    "KAKAO" -> R.string.settings_kakao to R.drawable.settings_logo_kakao
                    "GOOGLE" -> R.string.settings_google to R.drawable.settings_logo_google
                    "APPLE" -> R.string.settings_apple to R.drawable.settings_logo_apple
                    else -> null
                }
                if (provider != null) SettingItem(stringResource(R.string.settings_provider, stringResource(provider.first)), provider.second)
                SettingItem(stringResource(R.string.settings_logout), R.drawable.settings_log_out, { confirm = R.string.settings_logout })
                SettingItem(stringResource(R.string.settings_withdraw), R.drawable.settings_secession, { confirm = R.string.settings_withdraw })
            } else SettingItem(stringResource(R.string.settings_login), R.drawable.settings_log_out, onLogin)
        }
    }
    if (confirm != null && !state.isLoggingOut && !state.isWithdrawing) {
        val withdraw = confirm == R.string.settings_withdraw
        SettingsDialog(
            title = if (withdraw) R.string.settings_withdraw else R.string.settings_logout_question,
            message = if (!withdraw) null else if (state.provider.equals("APPLE", true)) R.string.settings_withdraw_apple_message else R.string.settings_withdraw_message,
            action = if (withdraw) R.string.settings_withdraw_confirm else R.string.settings_logout,
            onAction = { confirm = null; if (withdraw) onWithdraw() else onLogout() },
            cancel = R.string.settings_cancel, onCancel = { confirm = null }, destructive = withdraw,
        )
    }
}
