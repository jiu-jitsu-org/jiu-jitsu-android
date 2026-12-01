package kr.bjj_oss.setting.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.NoticeSettingInfo
import kr.bjj_oss.setting.R
import kr.bjj_oss.setting.components.*
import kr.bjj_oss.setting.viewmodel.Category

@Composable
internal fun NotificationScreen(
    setting: NoticeSettingInfo?, allowed: Boolean?, onEnable: () -> Unit,
    onChange: (Category, Boolean) -> Unit, padding: PaddingValues, onBack: () -> Unit, onRetry: (() -> Unit)?,
) {
    SettingsPage(R.string.settings_notification, padding, onBack) {
        if (allowed == false) Row(Modifier.fillMaxWidth()
            .background(colorResource(R.color.settings_banner), RoundedCornerShape(16.dp)).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.settings_device_off), style = labelStyle(16), color = colorResource(R.color.settings_primary_text))
                Text(stringResource(R.string.settings_device_off_hint), style = labelStyle(14), color = colorResource(R.color.settings_secondary_text))
            }
            SettingButton(R.string.settings_device_enable, onEnable)
        }
        SettingCard {
            Category.entries.forEach { category ->
                ToggleRow(category.title, R.drawable.settings_bell, setting?.let(category::read),
                    { onChange(category, it) }, category.hint)
            }
        }
        if (onRetry != null) SettingButton(R.string.settings_retry, onRetry)
    }
}
