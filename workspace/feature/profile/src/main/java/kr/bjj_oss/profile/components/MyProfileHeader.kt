package kr.bjj_oss.profile.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.ProfileUiState
import kr.bjj_oss.ui.theme.ColorComponents

internal val headerFont = FontFamily(
    Font(R.font.my_header_medium, FontWeight.Medium),
    Font(R.font.my_header_semibold, FontWeight.SemiBold),
)

@Composable
internal fun MyProfileHeader(
    state: ProfileUiState,
    motion: AvatarMotion,
    topInsets: WindowInsets,
    foreground: Color,
    showSettings: Boolean,
    onSettings: () -> Unit,
    onVerification: () -> Unit,
    onImage: () -> Unit,
    onAvatarDisplayed: (String, Long?, String) -> Unit,
    onNickname: () -> Unit,
    onAcademy: () -> Unit,
    onPattern: () -> Unit,
) {
    val belt = state.community?.beltRank
    val academy = state.community?.academyName
    val needsAcademy = state.showsAcademyPrompt
    val pickLabel = stringResource(R.string.profile_pick_pattern)
    Box(Modifier.fillMaxWidth()) {
        val pick = if (belt != null && !state.isGuest) Modifier
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onPattern)
            .semantics { contentDescription = pickLabel } else Modifier
        ProfileHeaderBackground(belt, state.headerPattern, topInsets.asPaddingValues().calculateTopPadding() + 113.dp, Modifier.matchParentSize().then(pick))
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(topInsets)
                .padding(start = 20.dp, end = 20.dp, top = 57.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileAvatar(state, motion, onImage, onAvatarDisplayed)
            Spacer(Modifier.height(10.dp))
            val title = MaterialTheme.typography.titleSmall.copy(fontFamily = headerFont)
            val subtitle = MaterialTheme.typography.bodySmall.copy(fontFamily = headerFont)
            if (state.isGuest) {
                GreetingLine(stringResource(R.string.profile_hello), title, foreground, 29.dp)
                GreetingLine(stringResource(R.string.profile_guest_description), subtitle, foreground.copy(alpha = .7f), 32.dp)
            } else {
                HeaderEditRow(state.nickname, title, foreground, 1f, 29.dp, state.user?.role == "OWNER",
                    stringResource(R.string.profile_nickname_edit), !state.busy, onNickname)
                when {
                    academy != null -> HeaderEditRow(academy, subtitle, foreground, .7f, 32.dp, false,
                        stringResource(R.string.profile_academy_edit), !state.busy, onAcademy)
                    needsAcademy -> {
                        Spacer(Modifier.height(15.dp))
                        AcademyPrompt(!state.busy, onAcademy)
                    }
                    else -> Spacer(Modifier.height(32.dp))
                }
            }
            Spacer(Modifier.height(if (needsAcademy) 82.49.dp else 84.dp))
        }
        Row(
            Modifier.align(Alignment.TopEnd)
                .windowInsetsPadding(topInsets)
                .padding(top = 12.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // TODO 관장 사범 인증 막음 (261208 오픈 전 정책 변경 사항)
//            if (!state.isGuest && state.sessionReady) {
//                var expanded by remember { mutableStateOf(false) }
//                Box {
//                    HeaderIcon(R.drawable.profile_icon_menu, R.string.profile_more, 16.dp, foreground, !state.busy) {
//                        expanded = true
//                    }
//                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
//                        DropdownMenuItem(
//                            text = { Text(stringResource(R.string.profile_verification)) },
//                            onClick = { expanded = false; onVerification() },
//                            enabled = state.user != null,
//                        )
//                    }
//                }
//            }
            if (showSettings) HeaderIcon(R.drawable.settings_my_gear, R.string.profile_settings, 22.dp, foreground, true, onSettings)
        }
    }
}

@Composable
private fun HeaderIcon(icon: Int, label: Int, size: Dp, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(size), tint = color)
    }
}

@Composable
private fun GreetingLine(text: String, style: TextStyle, color: Color, minHeight: Dp) {
    Box(Modifier.heightIn(min = minHeight), contentAlignment = Alignment.Center) {
        Text(text, color = color, style = style, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HeaderEditRow(
    text: String, style: TextStyle, foreground: Color, alpha: Float, minHeight: Dp, owner: Boolean,
    editLabel: String, enabled: Boolean, onClick: () -> Unit,
) {
    Row(
        Modifier.offset(x = (-4).dp).heightIn(min = minHeight)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = editLabel, onClick = onClick)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (owner) {
            Image(painterResource(R.drawable.profile_icon_badge_check_light),
                stringResource(R.string.profile_verification_approved), Modifier.size(24.dp))
            Spacer(Modifier.width(5.dp))
        }
        HeaderSingleLine(text, style.copy(color = foreground.copy(alpha = alpha)), Modifier.weight(1f, fill = false))
        Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.profile_icon_pencil), if (text.isEmpty()) editLabel else null,
                Modifier.size(16.dp), tint = foreground.copy(alpha = .35f))
        }
    }
}

@Composable
internal fun HeaderSingleLine(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(
        text, modifier, style, maxLines = 1, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(style.fontSize * .8f, style.fontSize, .2.sp),
    )
}

@Composable
private fun AcademyPrompt(enabled: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val colors = ColorComponents.Button.Tint
    val background by animateColorAsState(
        when {
            !enabled -> colors.DisabledBg
            pressed -> colors.PressedBg
            else -> colors.DefaultBg
        }, tween(150, easing = CubicBezierEasing(0f, 0f, .58f, 1f)), label = "academyButton",
    )
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(background)
        .clickable(enabled = enabled, interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
        .heightIn(min = 32.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.profile_input_academy), color = if (enabled) colors.DefaultText else colors.DisabledText,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = headerFont))
    }
}
