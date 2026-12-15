package kr.bjj_oss.web

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kr.bjj_oss.webview.ConfirmResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebNativeSurfaces(controller: WebHostController) {
    when (val surface = controller.surface) {
        is WebSurface.Confirm -> {
            val request = surface.request
            AlertDialog(
                onDismissRequest = controller::dismissSurface,
                properties = DialogProperties(dismissOnClickOutside = request.dismissOnOutsideTap),
                title = {
                    val parts = request.titleParts
                    if (parts == null) Text(request.title) else Row {
                        Text(parts.truncatable, Modifier.weight(1f, fill = false), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(parts.suffix, maxLines = 1)
                    }
                },
                text = request.message?.let { { Text(it, Modifier.verticalScroll(rememberScrollState())) } },
                confirmButton = { TextButton(onClick = { controller.confirm(ConfirmResult.CONFIRM) }) {
                    Text(request.confirmText, color = if (request.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                } },
                dismissButton = { TextButton(onClick = { controller.confirm(ConfirmResult.CANCEL) }) {
                    Text(request.cancelText ?: stringResource(R.string.web_cancel))
                } },
            )
        }
        is WebSurface.Select -> key(surface) {
            var value by remember { mutableStateOf<String?>(null) }
            var custom by remember { mutableStateOf("") }
            ModalBottomSheet(
                onDismissRequest = controller::dismissSurface,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
                    Text(surface.request.title, style = MaterialTheme.typography.titleLarge)
                    surface.request.message?.let { Text(it, Modifier.padding(vertical = 12.dp)) }
                    surface.request.options.forEach { option ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(value == option.value, role = Role.RadioButton, onClick = { value = option.value })
                            .padding(vertical = 4.dp)) {
                            RadioButton(selected = value == option.value, onClick = null)
                            Text(option.label, Modifier.padding(start = 12.dp).weight(1f))
                        }
                    }
                    if (surface.request.options.any { it.value == value && it.allowsCustomText }) {
                        OutlinedTextField(value = custom, onValueChange = { custom = it.take(surface.request.customTextMaxLength) }, modifier = Modifier.fillMaxWidth(),
                            placeholder = surface.request.customTextPlaceholder?.let { { Text(it) } })
                    }
                    Button(onClick = { controller.select(value, custom) }, enabled = value != null,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text(surface.request.submitText) }
                }
            }
        }
        // iOS와 같이 제목에서 게스트가 시도한 행동을 알려 준다. 본문과 ‘로그인’·‘닫기’ 버튼은 모든 진입 경로에서 같다.
        is WebSurface.Login -> AlertDialog(
            onDismissRequest = controller::dismissSurface,
            title = { Text(stringResource(loginPromptTitleRes(surface.reason))) },
            text = { Text(stringResource(R.string.web_login_prompt_body)) },
            confirmButton = { TextButton(onClick = controller::startLogin) { Text(stringResource(R.string.web_login)) } },
            dismissButton = { TextButton(onClick = controller::dismissSurface) { Text(stringResource(R.string.web_close)) } },
        )
        null -> Unit
    }
}

/**
 * 웹이 AUTH_LOGIN_PROMPT에 보낸 [reason]을 게스트 로그인 안내의 제목 리소스로 변환한다.
 * 댓글과 답글처럼 비슷한 동작도 사용자가 실제로 누른 기능을 제목에서 구분할 수 있도록 각각 매핑한다.
 *
 * 앱에서 게스트가 자신의 이름을 눌렀을 때는 표시용 이유가 null이므로 기본 제목을 쓴다.
 * 이때 별도로 기록하는 analyticsReason은 제목 선택에 사용하지 않는다.
 */
@androidx.annotation.StringRes
internal fun loginPromptTitleRes(reason: String?): Int = when (reason) {
    "like" -> R.string.web_login_prompt_title_like
    "save" -> R.string.web_login_prompt_title_save
    "write" -> R.string.web_login_prompt_title_write
    "comment" -> R.string.web_login_prompt_title_comment
    "reply" -> R.string.web_login_prompt_title_reply
    "vote" -> R.string.web_login_prompt_title_vote
    "interest" -> R.string.web_login_prompt_title_interest
    "interest_filter" -> R.string.web_login_prompt_title_interest_filter
    "alert" -> R.string.web_login_prompt_title_alert
    "info_report" -> R.string.web_login_prompt_title_info_report
    "record" -> R.string.web_login_prompt_title_record
    "report" -> R.string.web_login_prompt_title_report
    "block" -> R.string.web_login_prompt_title_block
    "profile" -> R.string.web_login_prompt_title_profile
    // iOS와 동일하게 session_expired와 my_tab도 기본 제목을 쓴다. 이유가 빠지거나 웹이 새 값을 보내도 이 분기로 온다.
    else -> R.string.web_login_prompt_title_default
}
