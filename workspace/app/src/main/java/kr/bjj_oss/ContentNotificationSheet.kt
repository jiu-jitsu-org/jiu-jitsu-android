package kr.bjj_oss

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import kr.bjj_oss.ui.components.button.PressableTextButton
import kr.bjj_oss.ui.components.button.PrimaryCTAButton
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.theme.Typography

internal enum class ContentPromptReason(val title: Int, val message: Int, val delayMillis: Long, val trigger: String) {
    Content(R.string.content_prompt_title, R.string.content_prompt_message, 700, "content_create"),
    Vote(R.string.vote_prompt_title, R.string.vote_prompt_message, 1000, "balance_vote"),
}

internal class ContentPrompt(val reason: ContentPromptReason, val eligible: () -> Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentNotificationSheet(reason: ContentPromptReason, onAllow: () -> Unit, onLater: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onLater,
        containerColor = ColorComponents.BottomSheet.Selected.Container.Background,
        dragHandle = {
            // iOS와 같은 24dp 상단 영역에 손잡이를 가운데 배치한다.
            Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                Spacer(Modifier.size(48.dp, 4.dp).background(ColorComponents.BottomSheet.Selected.Container.Handle, CircleShape))
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 제목이 알림 안내의 의미를 전달하므로 장식용 종은 TalkBack에서 중복 낭독하지 않는다.
            Icon(
                painter = painterResource(R.drawable.content_prompt_bell),
                contentDescription = null,
                tint = ColorSemantic.Interactive.InteractivePrimary,
                modifier = Modifier.padding(vertical = 12.dp).size(32.dp),
            )
            // 글·댓글과 투표는 문구만 다르다. 글꼴을 확대하면 76dp 기준 높이보다 더 자랄 수 있다.
            Column(
                Modifier.fillMaxWidth().heightIn(min = 76.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(reason.title), style = Typography.titleSmall,
                    color = ColorComponents.SectionHeader.Title, textAlign = TextAlign.Center)
                Text(stringResource(reason.message), style = Typography.bodySmall,
                    color = ColorComponents.SectionHeader.SubTitle, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(20.dp))
            // 권한 요청은 기본 버튼에만 연결한다. ‘나중에’와 시트 닫기는 같은 보류 처리를 사용한다.
            PrimaryCTAButton(
                text = stringResource(R.string.push_prompt_allow),
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth().heightIn(min = 51.dp),
            )
            Spacer(Modifier.height(4.dp))
            PressableTextButton(
                text = stringResource(R.string.push_prompt_later),
                onClick = onLater,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            )
        }
    }
}
