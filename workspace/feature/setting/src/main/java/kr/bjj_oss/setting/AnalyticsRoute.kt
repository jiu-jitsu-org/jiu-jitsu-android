package kr.bjj_oss.setting

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.*
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.setting.components.*
import kr.bjj_oss.setting.viewmodel.SettingViewModel

@Composable
fun AnalyticsRoute(model: SettingViewModel, onPrivacy: () -> Unit, onBack: () -> Unit, padding: PaddingValues) {
    val enabled by model.analytics.enabled.collectAsStateWithLifecycle()
    SettingsPage(R.string.settings_analytics, padding, onBack, gap = 12.dp) {
        SettingCard { ToggleRow(R.string.settings_enable_analytics, R.drawable.settings_chart_pie, enabled, model.analytics::setEnabled) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.settings_analytics_description, R.string.settings_analytics_off_hint).forEach {
                Text(stringResource(it), style = labelStyle(12), color = colorResource(R.color.settings_secondary_text))
            }
            val label = stringResource(R.string.settings_view_privacy)
            Text(buildAnnotatedString {
                withLink(LinkAnnotation.Clickable("privacy", linkInteractionListener = { onPrivacy() })) { append(label) }
            }, Modifier.heightIn(min = 44.dp), style = labelStyle(12).copy(textDecoration = TextDecoration.Underline),
                color = colorResource(R.color.settings_secondary_text))
        }
    }
}
