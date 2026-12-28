package kr.bjj_oss.ui.components.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kr.bjj_oss.ui.theme.BrandBlue
import kr.bjj_oss.ui.theme.CoolGray50
import kr.bjj_oss.ui.theme.CoolGray900
import kr.bjj_oss.ui.theme.White

data class AlertAction(val label: String, val onClick: () -> Unit, val enabled: Boolean = true)

/**
 * 바깥 터치는 모든 앱 알럿에서 무시한다. 뒤로가기는 화면마다 의미가 다르므로 호출자가
 * 처리한다. 예를 들어 서버 연결 실패에서는 태스크를 배경으로 보내고 필수 업데이트에서는 종료한다.
 * 제목 슬롯은 웹과 공개 프로필에서 긴 닉네임만 줄이고 접미사를 남길 때도 같은 서체를 제공한다.
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    primary: AlertAction,
    message: String? = null,
    secondary: AlertAction? = null,
    destructive: Boolean = false,
    dismissOnBackPress: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Dialog(onDismissRequest, DialogProperties(
        dismissOnBackPress = dismissOnBackPress, dismissOnClickOutside = false, usePlatformDefaultWidth = false,
    )) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.4f) }
        Surface(modifier.padding(horizontal = 27.5.dp).widthIn(max = 480.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp), color = White, contentColor = CoolGray900) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                // 앱 테마에서 headlineSmall은 하단 탭에도 쓰는 12sp 버튼 스타일이다.
                ProvideTextStyle(MaterialTheme.typography.titleMedium, title)
                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 버튼 수에 따라 가용 폭을 균등 분배하고, 글꼴 확대 시에는 51dp 이상으로 늘린다.
                    if (secondary != null) AlertButton(secondary, CoolGray50, CoolGray900, Modifier.weight(1f))
                    AlertButton(primary, if (destructive) Color(0xFFE52012) else BrandBlue, White, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AlertButton(action: AlertAction, background: Color, foreground: Color, modifier: Modifier) {
    Button(onClick = action.onClick, enabled = action.enabled, modifier = modifier.heightIn(min = 51.dp),
        shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground)) {
        Text(action.label, style = MaterialTheme.typography.headlineMedium)
    }
}
