package kr.bjj_oss.profile.screen

import kr.bjj_oss.ui.components.dialog.AlertAction
import kr.bjj_oss.ui.components.dialog.AppAlertDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.Serializable
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.*
import kr.bjj_oss.profile.viewmodel.PublicProfileViewModel

/** [from]: `profile_view`의 from 사전 값. 프로필을 연 화면에서 앱이 정해 넘긴다(분석 전용, 모르면 null). */
@Serializable
data class PublicProfileDestination(val userId: Int, val from: String? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    onBack: () -> Unit, model: PublicProfileViewModel = hiltViewModel(),
) {
    val hasOpenedFavorites by model.hasOpenedFavorites.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val author = state.author
    val context = LocalContext.current
    LaunchedEffect(model) {
        model.events.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    var menu by rememberSaveable { mutableStateOf(false) }
    var report by rememberSaveable { mutableStateOf(false) }
    var confirmBlock by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (!state.busy) onBack() }
    Surface(Modifier.fillMaxSize()) {
        ProfilePane(Modifier.fillMaxSize()) {
            val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val topRowHeight = 48.dp
            val contentTop = statusBarHeight + topRowHeight
            if (author != null) PublicProfileContent(author, contentTop, hasOpenedFavorites, model::recordFavoritesOpened)
            else Box(Modifier.fillMaxSize().padding(top = contentTop), contentAlignment = Alignment.Center) {
                if (state.failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.public_profile_failed))
                    TextButton(onClick = model::retry) { Text(stringResource(R.string.profile_retry)) }
                } else if (!state.missing) CircularProgressIndicator()
            }
            Row(
                Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxWidth()
                    .padding(top = statusBarHeight).height(topRowHeight).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, enabled = !state.busy) {
                    Icon(painterResource(R.drawable.profile_icon_arrow_left), stringResource(R.string.profile_back))
                }
                Spacer(Modifier.weight(1f))
                if (state.canModerate && author != null) Box {
                    IconButton(onClick = { menu = true }, enabled = !state.busy) {
                        Icon(painterResource(R.drawable.profile_icon_menu), stringResource(R.string.profile_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.public_profile_report)) },
                            onClick = { menu = false; report = true })
                        author.isBlocked?.let { blocked ->
                            DropdownMenuItem(text = {
                                Text(
                                    stringResource(if (blocked) R.string.public_profile_unblock else R.string.public_profile_block),
                                    color = if (blocked) LocalContentColor.current else MaterialTheme.colorScheme.error,
                                )
                            },
                                onClick = { menu = false; if (blocked) model.setBlocked(false) else confirmBlock = true })
                        }
                    }
                }
            }
        }
    }
    if (state.missing) AppAlertDialog(onDismissRequest = onBack,
        title = { Text(stringResource(R.string.public_profile_missing)) },
        message = stringResource(R.string.public_profile_missing_message),
        primary = AlertAction(stringResource(R.string.profile_confirm), onBack))
    // 취소는 확인창만 닫는다. 차단 요청은 빨간 버튼을 눌렀을 때만 보낸다.
    if (state.canModerate && confirmBlock) AppAlertDialog(onDismissRequest = { confirmBlock = false },
        title = { BlockTitle(author?.profile?.nickname.orEmpty()) },
        message = stringResource(R.string.public_profile_block_message),
        secondary = AlertAction(stringResource(R.string.profile_cancel), { confirmBlock = false }),
        destructive = true,
        primary = AlertAction(stringResource(R.string.public_profile_block_action), { confirmBlock = false; model.setBlocked(true) }, enabled = !state.busy))
    if (state.canModerate && state.offerBlock) AppAlertDialog(onDismissRequest = model::dismissBlockOffer,
        title = { Text(stringResource(R.string.public_profile_report_done)) },
        message = stringResource(R.string.public_profile_offer_block, author?.profile?.nickname.orEmpty()),
        destructive = true,
        primary = AlertAction(stringResource(R.string.public_profile_block_action), model::blockAfterReport, enabled = !state.busy),
        secondary = AlertAction(stringResource(R.string.public_profile_offer_block_later), model::dismissBlockOffer, enabled = !state.busy))
    if (state.canModerate && report) ReportSheet(onClose = { report = false }, onReport = { reason, detail ->
        report = false
        model.report(reason, detail)
    })
    if (state.promptBelt) {
        val saving by rememberUpdatedState(state.busy)
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !saving })
        ModalBottomSheet(modifier = beltSheetPaneModifier(), sheetState = sheet, sheetMaxWidth = 600.dp,
            onDismissRequest = model::dismissBelt) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(stringResource(R.string.public_profile_belt_prompt), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(if (state.beltFailed) R.string.public_profile_belt_failed else R.string.public_profile_belt_prompt_message),
                        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                }
                if (state.busy) CircularProgressIndicator(Modifier.padding(16.dp))
                // BeltPickerSheet owns scrolling, so give it finite height inside this scrollable sheet.
                Box(Modifier.heightIn(max = 560.dp)) { BeltPickerSheet(null, null, showTitle = false, onConfirm = model::saveBelt) }
                TextButton(onClick = model::dismissBelt, enabled = !state.busy) { Text(stringResource(R.string.public_profile_later)) }
            }
        }
    }
}

private val reportCodes = listOf("ABUSE", "SPAM", "ADULT", "INCITEMENT", "HARASSMENT", "RIGHTS_VIOLATION", "ILLEGAL_FILMING", "OTHER")

/** 긴 닉네임은 말줄임하고 '님 차단'은 남긴다(웹 Confirm titleParts와 같음). */
@Composable
private fun BlockTitle(nickname: String) {
    val title = stringResource(R.string.public_profile_block_title, nickname)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = title }) {
        Text(nickname, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title.removePrefix(nickname), maxLines = 1)
    }
}

/** 웹 글 · 댓글 신고와 같은 사유 시트(제목 · 익명 안내 · 사유 · '기타' 입력, iOS SelectSheet). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSheet(onClose: () -> Unit, onReport: (String, String?) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(modifier = beltSheetPaneModifier(), onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.public_profile_report_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.public_profile_report_message), Modifier.padding(vertical = 12.dp))
            val labels = stringArrayResource(R.array.public_profile_reasons)
            reportCodes.forEachIndexed { index, code ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected == code, role = Role.RadioButton, onClick = { selected = code })
                    .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected == code, onClick = null)
                    Text(labels[index], Modifier.padding(start = 12.dp).weight(1f))
                }
            }
            if (selected == "OTHER") OutlinedTextField(detail, { detail = it.take(200) }, Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.public_profile_reason_detail)) })
            Button(onClick = { selected?.let { onReport(it, detail.trim().takeIf { text -> it == "OTHER" && text.isNotEmpty() }) } },
                enabled = selected != null, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Text(stringResource(R.string.public_profile_report))
            }
        }
    }
}
