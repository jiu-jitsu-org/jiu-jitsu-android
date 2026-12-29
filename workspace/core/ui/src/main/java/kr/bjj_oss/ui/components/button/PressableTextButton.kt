package kr.bjj_oss.ui.components.button

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.Typography

@Composable
fun PressableTextButton(
    text: String,
    textStyle: TextStyle = Typography.bodyMedium,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    enabledBgColor: Color = ColorComponents.Button.Text.DefaultBg,
    pressedBgColor: Color = ColorComponents.Button.Text.PressedBg,
    disabledBgColor: Color = ColorComponents.Button.Text.DisabledBg,
    enableTextColor: Color = ColorComponents.Button.Text.DefaultText,
    pressedTextColor: Color = ColorComponents.Button.Text.PressedText,
    disabledTextColor: Color = ColorComponents.Button.Text.DisabledText,
    roundedCorner: Dp = 15.dp,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 10.dp,
    textModifier: Modifier = Modifier,
) {
    PressableButton(
        text = text,
        textStyle = textStyle,
        textModifier = textModifier,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        enabledBgColor = enabledBgColor,
        pressedBgColor = pressedBgColor,
        disabledBgColor = disabledBgColor,
        enableTextColor = enableTextColor,
        pressedTextColor = pressedTextColor,
        disabledTextColor = disabledTextColor,
        roundedCorner = roundedCorner,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
    )
}