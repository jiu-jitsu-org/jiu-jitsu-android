package kr.bjj_oss

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal enum class ContentPromptReason(val title: Int, val message: Int, val delayMillis: Long, val trigger: String) {
    Content(R.string.content_prompt_title, R.string.content_prompt_message, 700, "content_create"),
    Vote(R.string.vote_prompt_title, R.string.vote_prompt_message, 1000, "balance_vote"),
}

internal class ContentPrompt(val reason: ContentPromptReason, val eligible: () -> Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentNotificationSheet(reason: ContentPromptReason, onAllow: () -> Unit, onLater: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onLater) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(reason.title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(reason.message), textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.push_prompt_allow)) }
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.push_prompt_later)) }
        }
    }
}
