package kr.bjj_oss.setting.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kr.bjj_oss.setting.R
import kr.bjj_oss.ui.theme.ColorSemantic

private val settingsFont = FontFamily(
    Font(kr.bjj_oss.ui.R.font.pretendard_medium, FontWeight.Medium),
    Font(kr.bjj_oss.ui.R.font.pretendard_semibold, FontWeight.SemiBold),
)

@Composable
internal fun labelStyle(size: Int, bold: Boolean = false) = MaterialTheme.typography.bodyMedium.copy(
    fontFamily = settingsFont, fontSize = size.sp, lineHeight = (size * 1.4f).sp,
    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
)

@Composable
internal fun SettingsPage(title: Int, padding: PaddingValues, onBack: () -> Unit, gap: Dp = 16.dp,
                         content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(colorResource(R.color.settings_background)).padding(padding),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 44.dp)) {
            Box(Modifier.align(Alignment.CenterStart).size(32.dp).clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.settings_chevron_left), stringResource(R.string.settings_back),
                    Modifier.size(24.dp), tint = colorResource(R.color.settings_secondary_text))
            }
            Text(stringResource(title), Modifier.align(Alignment.Center).padding(horizontal = 34.dp),
                style = labelStyle(18, true), color = colorResource(R.color.settings_primary_text))
        }
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}

@Composable
internal fun SettingCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(colorResource(R.color.settings_card), RoundedCornerShape(16.dp))
        .padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/**
 * [description]을 주면 줄 안의 글자 대신 그 문장 하나로 읽힌다. 누름 역할과 [clickLabel]은 바깥 clickable에
 * 있어 그대로 남는다.
 */
@Composable
internal fun SettingItem(title: String, icon: Int, onClick: (() -> Unit)? = null,
                         chevron: Boolean = onClick != null, description: String? = null, clickLabel: String? = null,
                         trailing: @Composable (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val action = if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else
        Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button,
            onClickLabel = clickLabel, onClick = onClick)
    val announcement = if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description }
    Box(Modifier.fillMaxWidth().then(action).then(announcement)) {
        if (pressed) Box(Modifier.matchParentSize().padding(horizontal = 8.dp)
            .background(colorResource(R.color.settings_pressed), RoundedCornerShape(10.dp)))
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 16.dp, end = if (chevron) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingIcon(icon)
            Text(title, Modifier.weight(1f), style = labelStyle(14), color = colorResource(R.color.settings_primary_text))
            trailing?.invoke()
            if (chevron) Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.settings_chevron_right), null, Modifier.size(18.dp),
                    tint = colorResource(R.color.settings_secondary_text))
            }
        }
    }
}

@Composable
private fun SettingIcon(icon: Int) = Icon(painterResource(icon), null, Modifier.size(18.dp),
    tint = colorResource(R.color.settings_primary_text))

/** 줄 안의 눌리지 않는 작은 표시. 줄 전체가 눌릴 때 옆 글자와 같은 크기로 붙인다. */
@Composable
internal fun SettingCapsule(label: Int) {
    Box(Modifier.heightIn(min = 24.dp).background(ColorSemantic.Surface.SurfaceSecondary, CircleShape)
        .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(label), style = labelStyle(12), color = ColorSemantic.Text.TextPrimary)
    }
}

@Composable
internal fun ToggleRow(title: Int, icon: Int, checked: Boolean?, onChange: (Boolean) -> Unit, hint: Int? = null) {
    val text = stringResource(title)
    val subtitle = hint?.let { stringResource(it) }
    val skeleton = colorResource(R.color.settings_skeleton)
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = if (hint == null) 0.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingIcon(icon)
        Column(Modifier.weight(1f).then(if (checked != null) Modifier.clearAndSetSemantics {} else Modifier),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = labelStyle(14), color = if (checked == null) Color.Transparent else colorResource(R.color.settings_primary_text),
                modifier = if (checked == null) Modifier.background(skeleton, RoundedCornerShape(4.dp)) else Modifier)
            if (subtitle != null) Text(subtitle, style = labelStyle(12),
                color = if (checked == null) Color.Transparent else colorResource(R.color.settings_secondary_text),
                modifier = if (checked == null) Modifier.background(skeleton, RoundedCornerShape(4.dp)) else Modifier)
        }
        if (checked == null) Box(Modifier.size(51.dp, 31.dp).background(skeleton, RoundedCornerShape(50)))
        else Switch(checked, onChange, modifier = Modifier.semantics {
            contentDescription = listOfNotNull(text, subtitle).joinToString(", ")
        }, colors = SwitchDefaults.colors(checkedTrackColor = colorResource(R.color.settings_accent), checkedThumbColor = Color.White))
    }
}

@Composable
internal fun SettingButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier,
                          destructive: Boolean = false, neutral: Boolean = false, small: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        destructive -> R.color.settings_destructive
        neutral && pressed -> R.color.settings_pressed
        neutral -> R.color.settings_skeleton
        pressed -> R.color.settings_accent_pressed
        else -> R.color.settings_accent
    }
    Box(modifier.heightIn(min = if (small) 32.dp else 51.dp).clip(RoundedCornerShape(10.dp))
        .background(colorResource(bg)).clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(label), style = labelStyle(if (small) 12 else 16, true),
            color = colorResource(if (neutral) R.color.settings_primary_text else R.color.settings_on_accent))
    }
}

@Composable
internal fun SettingsDialog(title: Int, message: Int?, action: Int, onAction: () -> Unit,
                            cancel: Int? = null, onCancel: () -> Unit = {}, destructive: Boolean = false) {
    Dialog(onDismissRequest = if (cancel == null) onAction else onCancel,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        SettingsDim()
        Column(Modifier.padding(horizontal = 27.5.dp).widthIn(max = 480.dp).fillMaxWidth()
            .background(colorResource(R.color.settings_card), RoundedCornerShape(20.dp))
            .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(title), style = labelStyle(20, true), color = colorResource(R.color.settings_primary_text))
            if (message != null) Text(stringResource(message), style = labelStyle(16), color = colorResource(R.color.settings_primary_text))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cancel != null) SettingButton(cancel, onCancel, Modifier.weight(1f), neutral = true, small = false)
                SettingButton(action, onAction, Modifier.weight(1f), destructive = destructive, small = false)
            }
        }
    }
}

@Composable
internal fun SettingsDim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect { window?.setDimAmount(0.4f) }
}
