package kr.bjj_oss.profile.screen

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.*
import kr.bjj_oss.profile.viewmodel.*
import kr.bjj_oss.ui.components.picker.VerticalWheelPicker
import java.time.Year

@Composable
fun CompetitionInfoScreen(
    modifier: Modifier, padding: PaddingValues, onCompleteClick: () -> Unit,
    onBackClick: () -> Unit, onEditFinished: (suspend () -> Int) -> Unit, originalIndex: Int = -1, groupKey: String? = null,
    webName: String? = null, webYear: Int? = null, webId: Int? = null
) {
    val model = hiltViewModel<ModifyCompetitionViewModel>()
    LaunchedEffect(model) { model.initialize(originalIndex, groupKey, webName, webYear, webId) }
    val state by model.state.collectAsStateWithLifecycle()
    var deleting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val done = state.step == CompetitionStep.COMPLETE
    val division = state.step == CompetitionStep.DIVISION
    BackHandler(enabled = !deleting && !picking) { model.back(onBackClick) }
    ProfilePane(modifier.fillMaxSize().background(Color.White).padding(padding).consumeWindowInsets(padding)
        .imePadding()) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (!done) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ model.back(onBackClick) }, enabled = !state.saving) {
                        Icon(painterResource(R.drawable.profile_icon_arrow_left), stringResource(R.string.profile_back))
                    }
                    Text(stringResource(if (state.editing) R.string.record_edit else if (state.fixedGroup)
                        R.string.profile_division_add else R.string.profile_competition_title),
                        Modifier.weight(1f), textAlign = TextAlign.Center)
                    TextButton({ if (state.editing) deleting = true else onBackClick() }, enabled = !state.saving) {
                        Text(stringResource(if (state.editing) R.string.profile_delete else R.string.profile_cancel))
                    }
                }
                val count = if (state.fixedGroup) 2 else 4
                val current = if (division) count else state.step.ordinal + 1
                val progress = stringResource(R.string.record_progress, count, current)
                Row(Modifier.padding(top = 4.dp).width(160.dp).semantics { contentDescription = progress },
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(count) { index ->
                        Spacer(Modifier.weight(1f).height(4.dp).background(
                            if (index < current) Color(0xFF3978FF) else Color(0xFFE3E5E9), CircleShape))
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val availableHeight = maxHeight
            AnimatedContent(state.step, Modifier.fillMaxSize(), transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                slideInHorizontally(tween(300)) { direction * it } togetherWith
                    slideOutHorizontally(tween(300)) { -direction * it }
            }, label = "competition step") { step ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = if (step == CompetitionStep.COMPLETE) 0.dp else 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (step != CompetitionStep.COMPLETE) Text(stringResource(when (step) {
                        CompetitionStep.RESULT -> R.string.profile_competition_result_title
                        CompetitionStep.NAME -> R.string.record_name
                        CompetitionStep.YEAR -> R.string.record_year
                        else -> R.string.record_division
                    }), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    when (step) {
                        CompetitionStep.RESULT -> {
                            val ranks = listOf("GOLD", "SILVER", "BRONZE", "PARTICIPATION")
                            val labels = ranks.map { medalLabel(it.toCompetitionRank()) }
                            Spacer(Modifier.height((availableHeight / 2 - 324.dp).coerceAtLeast(0.dp)))
                            VerticalWheelPicker(ranks, ranks.indexOf(state.rank), { _, rank -> if (model.state.value.step == step) model.rank(rank) },
                                visibleCount = 5, itemWidth = 200.dp, itemHeight = 56.dp, rowContent = { rank ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MedalIcon(rank.toCompetitionRank())
                                        Text(labels[ranks.indexOf(rank)])
                                    }
                                })
                        }
                        CompetitionStep.YEAR -> {
                            val years = remember { (maxOf(Year.now().value, state.year) downTo minOf(1990, state.year)).toList() }
                            Spacer(Modifier.height((availableHeight / 2 - 324.dp).coerceAtLeast(0.dp)))
                            val yearFormat = stringResource(R.string.record_year_value)
                            VerticalWheelPicker(years, years.indexOf(state.year), { _, year -> if (model.state.value.step == step) model.year(year) },
                                visibleCount = 5, itemWidth = 200.dp, itemHeight = 56.dp, itemText = { yearFormat.format(it) })
                        }
                        CompetitionStep.NAME -> {
                            val requester = remember { FocusRequester() }
                            LaunchedEffect(Unit) { requester.requestFocus() }
                            androidx.compose.foundation.text.BasicTextField(state.name, model::name,
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 16.dp).focusRequester(requester),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { if (model.state.value.step == step) model.next() }))
                            state.suggestions.take(20).forEach { item ->
                                TextButton({ model.suggestion(item) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text(highlightSuggestion(item.name, state.name), Modifier.fillMaxWidth())
                                }
                            }
                            if (state.suggestions.size > 20) Text(stringResource(R.string.record_more))
                        }
                        CompetitionStep.DIVISION -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("GI", "NO_GI").forEach { uniform ->
                                    FilterChip(state.uniform == uniform, { model.uniform(uniform) },
                                        { Text(stringResource(if (uniform == "GI") R.string.profile_gi else R.string.profile_no_gi)) })
                                }
                            }
                            Spacer(Modifier.height(((availableHeight - 360.dp) / 3).coerceAtLeast(0.dp)))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(state.weight, model::weight, Modifier.width(150.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    textStyle = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                                    enabled = !state.unlimited && !state.absolute, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                                Text(stringResource(R.string.record_limit), Modifier.padding(start = 8.dp))
                            }
                            listOf(R.string.profile_unlimited to state.unlimited, R.string.profile_absolute to state.absolute).forEach { (label, checked) ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    focus.clearFocus()
                                    if (label == R.string.profile_unlimited) model.unlimited(!checked) else model.absolute(!checked)
                                }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(label), Modifier.weight(1f))
                                    Checkbox(checked, null)
                                }
                            }
                            TextButton({ focus.clearFocus(); picking = true }, Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.profile_competition_belt), Modifier.weight(1f))
                                Text(beltLabel(state.belt.toBeltRank()))
                            }
                        }
                        CompetitionStep.COMPLETE -> {
                            val last = state.completedEntries.lastOrNull()
                            CompetitionStage(last, state.profileBelt, state.celebrate)
                            Text(stringResource(R.string.record_saved), style = MaterialTheme.typography.headlineMedium)
                            state.completedEntries.forEach { entry ->
                                val name = entry.competitionName.orEmpty()
                                val title = listOfNotNull(entry.competitionYear?.toString()?.takeUnless { it in name }, name).joinToString(" ")
                                val rank = medalLabel(entry.competitionRank)
                                Text(title + " · " + listOf(divisionLabel(entry, false), rank).distinct().joinToString(" "))
                            }
                            Text(stringResource(R.string.record_another))
                        }
                    }
                }
            }
            }
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (done) OutlinedButton(model::anotherDivision, Modifier.fillMaxWidth()) { Text(stringResource(R.string.profile_division_add)) }
            ProfileSubmit(stringResource(when {
                division && keyboard -> R.string.profile_confirm
                division || done -> R.string.record_done
                else -> R.string.profile_next
            }), !state.saving && (state.step != CompetitionStep.NAME || state.name.isNotBlank()) && state.error != R.string.profile_division_removed) {
                if (done) onCompleteClick() else if (division && keyboard) focus.clearFocus() else if (division && state.editing) model.editOperation(false)?.let(onEditFinished) else model.next()
            }
            if (division && !state.editing && !keyboard) TextButton({ model.save(true) }, enabled = !state.saving) { Text(stringResource(R.string.record_skip)) }
            Spacer(Modifier.height(if (keyboard) 4.dp else 24.dp))
        }
        if (state.saving) Surface(Modifier.fillMaxSize().clickable(indication = null,
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {},
            color = Color.White.copy(alpha = .5f)) { Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
    }
    if (picking) Dialog({ picking = false }, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        var draft by rememberSaveable { mutableStateOf(state.belt ?: "WHITE") }
        val belts = listOf("BLACK", "BROWN", "PURPLE", "BLUE", "WHITE")
        val labels = belts.map { beltLabel(it.toBeltRank()) }
        ProfilePane(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()) {
        Column(Modifier.align(Alignment.Center).widthIn(max = 600.dp).fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                VerticalWheelPicker(belts, belts.indexOf(draft), { _, belt -> draft = belt }, itemWidth = 200.dp,
                    rowContent = { value ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            value.toBeltRank()?.let { PickerBeltIcon(it, value == draft) }
                            Text(labels[belts.indexOf(value)])
                        }
                    })
            }
            ProfileSubmit(stringResource(R.string.profile_confirm)) { model.belt(draft); picking = false }
            Spacer(Modifier.height(if (state.editing) 4.dp else 36.dp))
        }
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.profile_competition_delete_title)) },
        text = { Text(stringResource(R.string.record_delete_body, state.originalName)) },
        confirmButton = { TextButton({ deleting = false; model.editOperation(true)?.let(onEditFinished) }) { Text(stringResource(R.string.profile_delete)) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.profile_cancel)) } })
}

private fun highlightSuggestion(name: String, query: String): androidx.compose.ui.text.AnnotatedString {
    val indices = name.indices.filterNot { name[it].isWhitespace() }
    val compact = indices.joinToString("") { name[it].toString() }
    val term = query.filterNot(Char::isWhitespace)
    val start = compact.indexOf(term, ignoreCase = true)
    return androidx.compose.ui.text.buildAnnotatedString {
        append(name)
        if (start >= 0 && term.isNotEmpty()) addStyle(
            androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold),
            indices[start], indices[start + term.length - 1] + 1
        )
    }
}
