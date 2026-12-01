package kr.bjj_oss.profile.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.Serializable
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.*
import kr.bjj_oss.profile.viewmodel.PublicProfileViewModel

@Serializable
data class PublicProfileDestination(val userId: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    onBack: () -> Unit, model: PublicProfileViewModel = hiltViewModel(),
    padding: PaddingValues
) {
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
            Box(Modifier.widthIn(max = 680.dp).fillMaxSize())  {
                if (author != null) PublicProfileContent(author)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.public_profile_failed))
                        TextButton(onClick = model::retry) { Text(stringResource(R.string.profile_retry)) }
                    } else if (!state.missing) CircularProgressIndicator()
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = padding.calculateTopPadding()).align(Alignment.TopStart),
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
                                DropdownMenuItem(text = { Text(stringResource(if (blocked) R.string.public_profile_unblock else R.string.public_profile_block)) },
                                    onClick = { menu = false; if (blocked) model.setBlocked(false) else confirmBlock = true })
                            }
                        }
                    }
                }
            }

//            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize()) {
//                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
//                    IconButton(onClick = onBack, enabled = !state.busy) {
//                        Icon(painterResource(R.drawable.profile_icon_arrow_left), stringResource(R.string.profile_back))
//                    }
//                    Spacer(Modifier.weight(1f))
//                    if (state.canModerate && author != null) Box {
//                        IconButton(onClick = { menu = true }, enabled = !state.busy) {
//                            Icon(painterResource(R.drawable.profile_icon_menu), stringResource(R.string.profile_more))
//                        }
//                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
//                            DropdownMenuItem(text = { Text(stringResource(R.string.public_profile_report)) },
//                                onClick = { menu = false; report = true })
//                            author.isBlocked?.let { blocked ->
//                                DropdownMenuItem(text = { Text(stringResource(if (blocked) R.string.public_profile_unblock else R.string.public_profile_block)) },
//                                    onClick = { menu = false; if (blocked) model.setBlocked(false) else confirmBlock = true })
//                            }
//                        }
//                    }
//                }
//                if (author != null) PublicProfileContent(author)
//                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
//                    if (state.failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
//                        Text(stringResource(R.string.public_profile_failed))
//                        TextButton(onClick = model::retry) { Text(stringResource(R.string.profile_retry)) }
//                    } else if (!state.missing) CircularProgressIndicator()
//                }
//            }

        }
    }
    if (state.missing) AlertDialog(onDismissRequest = onBack,
        text = { Text(stringResource(R.string.public_profile_missing)) },
        confirmButton = { TextButton(onClick = onBack) { Text(stringResource(R.string.profile_confirm)) } })
    if (state.canModerate && confirmBlock) AlertDialog(onDismissRequest = { confirmBlock = false },
        text = { Text(stringResource(R.string.public_profile_block_confirm, author?.profile?.nickname.orEmpty())) },
        confirmButton = { TextButton(onClick = { confirmBlock = false; model.setBlocked(true) }) { Text(stringResource(R.string.public_profile_block)) } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(stringResource(R.string.profile_cancel)) } })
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
                Text(stringResource(R.string.public_profile_belt_prompt), style = MaterialTheme.typography.titleLarge)
                if (state.busy) CircularProgressIndicator(Modifier.padding(16.dp))
                // BeltPickerSheet owns scrolling, so give it finite height inside this scrollable sheet.
                Box(Modifier.heightIn(max = 560.dp)) { BeltPickerSheet(null, null, model::saveBelt) }
                TextButton(onClick = model::dismissBelt, enabled = !state.busy) { Text(stringResource(R.string.public_profile_later)) }
            }
        }
    }
}

private val reportCodes = listOf("ABUSE", "SPAM", "ADULT", "INCITEMENT", "HARASSMENT", "RIGHTS_VIOLATION", "ILLEGAL_FILMING", "OTHER")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSheet(onClose: () -> Unit, onReport: (String, String?) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(modifier = beltSheetPaneModifier(), onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.public_profile_report), style = MaterialTheme.typography.titleLarge)
            val labels = stringArrayResource(R.array.public_profile_reasons)
            reportCodes.forEachIndexed { index, code ->
                DropdownMenuItem(text = { Text(labels[index]) },
                    leadingIcon = { RadioButton(selected = selected == code, onClick = null) },
                    onClick = { selected = code })
            }
            if (selected == "OTHER") OutlinedTextField(detail, { detail = it.take(200) },
                label = { Text(stringResource(R.string.public_profile_reason_detail)) })
            Button(onClick = { selected?.let { onReport(it, detail.trim().takeIf { text -> it == "OTHER" && text.isNotEmpty() }) } },
                enabled = selected != null, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text(stringResource(R.string.public_profile_report))
            }
        }
    }
}
