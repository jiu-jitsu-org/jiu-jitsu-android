package kr.bjj_oss.profile.screen

import kr.bjj_oss.ui.components.dialog.AlertAction
import kr.bjj_oss.ui.components.dialog.AppAlertDialog
import android.widget.Toast
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.*
import kr.bjj_oss.profile.model.competitionTitle
import kr.bjj_oss.profile.viewmodel.*
import kr.bjj_oss.ui.components.picker.VerticalWheelPicker
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.R as UiR
import android.os.Build
import java.time.Year

@Composable
fun CompetitionInfoScreen(
    modifier: Modifier, padding: PaddingValues, onCompleteClick: () -> Unit,
    onBackClick: () -> Unit, onEditFinished: (suspend () -> Int) -> Unit, originalIndex: Int = -1, groupKey: String? = null,
    webName: String? = null, webYear: Int? = null, webId: Int? = null
) {
    val model = hiltViewModel<ModifyCompetitionViewModel>()
    // 재시도 버튼이 이 값을 바꾸면 같은 진입 인자로 초기화를 다시 실행한다. 일반 재구성에서는 조회를 반복하지 않는다.
    var loadAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(model, loadAttempt) { model.initialize(originalIndex, groupKey, webName, webYear, webId) }
    val state by model.state.collectAsStateWithLifecycle()
    // 저장 실패만 한 번 알린 뒤 소비한다. 삭제된 기록 안내는 재저장이 불가능한 이유라 계속 표시한다.
    val context = LocalContext.current
    LaunchedEffect(state.error) {
        if (state.error == R.string.profile_save_error) {
            Toast.makeText(context, R.string.profile_save_error, Toast.LENGTH_SHORT).show()
            model.saveErrorShown()
        }
    }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val done = state.step == CompetitionStep.COMPLETE
    val division = state.step == CompetitionStep.DIVISION
    BackHandler(enabled = !deleting && !picking) { model.back(onBackClick) }
    ProfilePane(modifier.blur(if (picking) 16.dp else 0.dp).fillMaxSize().background(Color.White).padding(padding)
        .consumeWindowInsets(padding).imePadding()) {
        // 입력 폼만 폭과 좌우 여백을 제한한다. 완료 단계의 머리줄과 무대는 힌지 안쪽 가용 폭을 모두 쓴다.
        val paneLayout = if (done) Modifier.background(CompetitionStageColor)
            else Modifier.widthIn(max = 600.dp).padding(horizontal = 20.dp)
        Column(Modifier.align(Alignment.TopCenter).then(paneLayout).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // 완료 화면은 이미 저장돼 되돌아갈 곳이 없으므로 제목만 남기고 뒤로 · 취소는 숨긴다(iOS).
            // 자리는 그대로 두어 제목이 단계마다 움직이지 않게 한다.
            val hidden = Modifier.alpha(if (done) 0f else 1f).semantics { if (done) hideFromAccessibility() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ model.back(onBackClick) }, hidden, enabled = !done && !state.saving && !state.loading) {
                    Icon(painterResource(R.drawable.profile_icon_arrow_left), stringResource(R.string.profile_back))
                }
                Text(stringResource(if (done) R.string.profile_competition_title else if (state.editing) R.string.record_edit
                    else if (state.fixedGroup) R.string.profile_division_add else R.string.profile_competition_title),
                    Modifier.weight(1f), textAlign = TextAlign.Center)
                TextButton({ if (state.editing) deleting = true else onBackClick() }, hidden, enabled = !done && !state.saving && !state.loading) {
                    Text(stringResource(if (state.editing) R.string.profile_delete else R.string.profile_cancel))
                }
            }
            // 수정할 기록이나 부문을 추가할 묶음을 불러올 때까지 입력 폼 대신 재시도를 표시한다. 저장 오류는 폼 안에서 처리한다.
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            if (state.error == R.string.profile_load_error) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.profile_load_error))
                    TextButton({ loadAttempt++ }, enabled = !state.saving) {
                        Text(stringResource(R.string.profile_retry))
                    }
                }
                return@Column
            }
            if (!done) {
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
                if (step == CompetitionStep.COMPLETE) {
                    CompetitionDoneBody(state)
                    return@AnimatedContent
                }
                // 대회명은 추천 목록만 스크롤하고, 휠 단계는 남은 높이를 드래그 영역으로 쓴다.
                val body = if (step == CompetitionStep.DIVISION)
                    Modifier.verticalScroll(rememberScrollState()) else Modifier
                Column(Modifier.fillMaxSize().then(body).padding(top = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(when (step) {
                        CompetitionStep.RESULT -> R.string.profile_competition_result_title
                        CompetitionStep.NAME -> R.string.record_name
                        CompetitionStep.YEAR -> R.string.record_year
                        else -> R.string.record_division
                    }), style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
                    when (step) {
                        CompetitionStep.RESULT -> {
                            val ranks = listOf("GOLD", "SILVER", "BRONZE", "PARTICIPATION")
                            val labels = ranks.map { medalLabel(it.toCompetitionRank()) }
                            VerticalWheelPicker(ranks, ranks.indexOf(state.rank), { _, rank -> if (model.state.value.step == step) model.rank(rank) },
                                expandDragArea = true, visibleCount = 5, itemWidth = 200.dp, itemHeight = 56.dp, rowContent = { rank ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MedalIcon(rank.toCompetitionRank())
                                        Text(labels[ranks.indexOf(rank)], fontSize = if (rank == state.rank) 24.sp else 20.sp)
                                    }
                                })
                        }
                        CompetitionStep.YEAR -> {
                            val years = remember { (maxOf(Year.now().value, state.year) downTo minOf(1990, state.year)).toList() }
                            val yearFormat = stringResource(R.string.record_year_value)
                            VerticalWheelPicker(years, years.indexOf(state.year), { _, year -> if (model.state.value.step == step) model.year(year) },
                                expandDragArea = true, visibleCount = 5, itemWidth = 200.dp, itemHeight = 56.dp, textSize = 24.sp, itemText = { yearFormat.format(it) })
                        }
                        CompetitionStep.NAME -> {
                            val requester = remember { FocusRequester() }
                            LaunchedEffect(Unit) { requester.requestFocus() }
                            androidx.compose.foundation.text.BasicTextField(state.name, model::name,
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 16.dp).focusRequester(requester),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.displayLarge.copy(textAlign = TextAlign.Center),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { if (model.state.value.step == step) model.next() }))
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                state.suggestions.take(20).forEach { item ->
                                    TextButton({ model.suggestion(item) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                        // 연도가 있는 대회는 고르면 그 해로 맞춰지므로 이름 뒤에 미리 보인다. 이름에 이미 있으면 반복하지 않는다(iOS).
                                        val year = item.year?.toString()?.takeUnless { it in item.name }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Text(highlightSuggestion(item.name, state.name), Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
                                            if (year != null) Text(year, style = MaterialTheme.typography.bodySmall,
                                                color = ColorSemantic.Text.TextTertiary)
                                        }
                                    }
                                }
                                if (state.suggestions.size > 20) Text(stringResource(R.string.record_more))
                            }
                        }
                        CompetitionStep.DIVISION -> {
                            Row(Modifier.width(160.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                .selectableGroup()) {
                                listOf("GI", "NO_GI").forEach { uniform ->
                                    val selected = state.uniform == uniform
                                    Box(Modifier.weight(1f).heightIn(min = 48.dp)
                                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                        .selectable(selected, enabled = !state.saving, role = Role.RadioButton) { model.uniform(uniform) },
                                        contentAlignment = Alignment.Center) {
                                        Text(stringResource(if (uniform == "GI") R.string.profile_gi else R.string.profile_no_gi),
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(((availableHeight - 360.dp) / 3).coerceAtLeast(0.dp)))
                            // VM이 입력을 다듬어 글자가 바뀌면('.' → '0.') 커서를 끝으로 보낸다. 그대로면 사용자가 둔 커서를 지킨다.
                            var typedWeight by remember { mutableStateOf(TextFieldValue(state.weight, TextRange(state.weight.length))) }
                            val weightField = if (typedWeight.text == state.weight) typedWeight
                                else TextFieldValue(state.weight, TextRange(state.weight.length))
                            // 선택을 풀면 기존 숫자와 커서를 복원하도록 표시값만 비운다.
                            val weightOff = state.unlimited || state.absolute
                            val weightStyle = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp,
                                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Row(Modifier.alpha(if (weightOff) .4f else 1f), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(if (weightOff) TextFieldValue("") else weightField, { typedWeight = it; model.weight(it.text) }, Modifier.width(150.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    textStyle = weightStyle,
                                    placeholder = { Text(stringResource(if (weightOff) R.string.record_weight_off else R.string.record_weight_hint),
                                        Modifier.fillMaxWidth(), style = weightStyle) },
                                    enabled = !weightOff && !state.saving, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                                Text(stringResource(R.string.record_limit), Modifier.padding(start = 8.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                listOf(R.string.profile_unlimited to state.unlimited, R.string.profile_absolute to state.absolute).forEach { (label, checked) ->
                                    Row(Modifier.toggleable(checked, enabled = !state.saving, role = Role.Checkbox) { value ->
                                        focus.clearFocus()
                                        if (label == R.string.profile_unlimited) model.unlimited(value) else model.absolute(value)
                                    }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(painterResource(UiR.drawable.ic_check), null, Modifier.size(20.dp)
                                            .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                            .padding(3.dp), tint = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(stringResource(label))
                                    }
                                }
                            }
                            val beltRank = state.belt.toBeltRank()
                            val beltName = beltRank?.let { beltLabel(it) }
                            TextButton({ focus.clearFocus(); picking = true },
                                Modifier.fillMaxWidth().semantics { if (beltName != null) stateDescription = beltName }, enabled = !state.saving) {
                                Text(stringResource(R.string.profile_competition_belt), Modifier.weight(1f))
                                // 고른 띠는 휠과 같은 그림으로, 고르기 전에는 글자로 둔다. 꺾쇠는 휠이 열린다는 표시(iOS).
                                if (beltRank != null) PickerBeltIcon(beltRank, true)
                                else Text(stringResource(R.string.record_belt_unselected))
                                Column(Modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy((-6).dp)) {
                                    listOf(-90f, 90f).forEach { degrees ->
                                        Icon(painterResource(UiR.drawable.ic_arow_right), null, Modifier.size(14.dp).rotate(degrees),
                                            tint = ColorSemantic.Icon.IconSecondary)
                                    }
                                }
                            }
                        }
                        CompetitionStep.COMPLETE -> Unit // 위에서 별도의 완료 레이아웃을 그린다.
                    }
                }
            }
            }
            state.error?.takeUnless { it == R.string.profile_save_error }?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            // 시트 하단은 항상 보이게 두고, 넓은 화면에서는 버튼의 읽기 폭만 제한한다.
            val footer = if (done) Modifier.fillMaxWidth().background(Color.White) else Modifier
            Box(footer, contentAlignment = Alignment.Center) {
                Column(if (done) Modifier.widthIn(max = 600.dp).padding(horizontal = 20.dp) else Modifier,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (done) {
                        // 한 부문만 나간 대부분은 '완료'로 닫으므로 부문 추가는 옅은 색 면의 보조 버튼으로 둔다(iOS).
                        Button(model::anotherDivision, Modifier.fillMaxWidth().heightIn(min = 51.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ColorComponents.Button.Tint.DefaultBg,
                                contentColor = ColorComponents.Button.Tint.DefaultText),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
                            Icon(painterResource(R.drawable.profile_icon_plus), null, Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.profile_division_add))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    // 벨트 휠이 열리면 같은 자리에 '확인'이 뜬다. 뒤의 '완료'가 흐림 너머로 파랗게 번져 보이지 않게 숨긴다(iOS).
                    Column(Modifier.alpha(if (picking) 0f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ProfileSubmit(stringResource(when {
                            division && state.saving -> R.string.record_saving
                            division && keyboard -> R.string.profile_confirm
                            division || done -> R.string.record_done
                            else -> R.string.profile_next
                        }), !state.saving && (state.step != CompetitionStep.NAME || state.name.isNotBlank()) && state.error != R.string.profile_division_removed) {
                            if (done) onCompleteClick() else if (division && keyboard) focus.clearFocus() else if (division && state.editing) model.editOperation(false)?.let(onEditFinished) else model.next()
                        }
                        if (division && !state.editing && !keyboard) TextButton({ model.save(true) }, enabled = !state.saving) { Text(stringResource(R.string.record_skip)) }
                    }
                    Spacer(Modifier.height(if (keyboard) 4.dp else 24.dp))
                }
            }
        }

    }
    if (picking) Dialog({ picking = false }, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        var draft by rememberSaveable { mutableStateOf(state.belt ?: "WHITE") }
        val belts = listOf("BLACK", "BROWN", "PURPLE", "BLUE", "WHITE")
        val labels = belts.map { beltLabel(it.toBeltRank()) }
        // 머리줄 · 진행 막대까지 흐리게 비치는 판으로 덮는다(iOS). 창을 검게 어둡게 하지 않고, 뒤 화면 흐림은
        // Android 12부터라 그 전에는 판을 더 불투명하게 둔다.
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
        val plate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) .6f else .92f
        ProfilePane(Modifier.fillMaxSize().background(ColorSemantic.Surface.SurfaceContainer.copy(alpha = plate)).safeDrawingPadding()) {
        Column(Modifier.align(Alignment.Center).widthIn(max = 600.dp).fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.profile_competition_belt), style = MaterialTheme.typography.titleLarge)
                VerticalWheelPicker(belts, belts.indexOf(draft), { _, belt -> draft = belt }, itemHeight = 56.dp, visibleCount = 5, expandDragArea = true, itemWidth = 200.dp,
                    rowContent = { value ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            value.toBeltRank()?.let { PickerBeltIcon(it, value == draft) }
                            Text(labels[belts.indexOf(value)], fontSize = if (value == draft) 24.sp else 20.sp)
                        }
                    })
            }
            ProfileSubmit(stringResource(R.string.profile_confirm)) { model.belt(draft); picking = false }
            Spacer(Modifier.height(if (state.editing) 4.dp else 36.dp))
        }
        }
    }
    if (deleting) AppAlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.profile_competition_delete_title)) },
        message = stringResource(R.string.record_delete_body, state.originalTitle),
        destructive = true,
        primary = AlertAction(stringResource(R.string.profile_delete), { deleting = false; model.editOperation(true)?.let(onEditFinished) }),
        secondary = AlertAction(stringResource(R.string.profile_cancel), { deleting = false }))
}

@Composable
private fun CompetitionDoneBody(state: CompetitionEditorState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val overlap = 20.dp
        // 버튼을 제외한 높이 안에서 시트를 내용만큼 먼저 측정한다. 무대가 280dp에 닿으면
        // 기록 목록만 스크롤한다. 가로 모드나 큰 글씨에서는 제목과 기록 한 줄의 공간을 우선한다.
        val titleStyle = MaterialTheme.typography.displayLarge.copy(lineHeight = 36.sp)
        val textSpace = with(LocalDensity.current) {
            titleStyle.lineHeight.toDp() + MaterialTheme.typography.bodyLarge.lineHeight.toDp()
        }
        val sheetLimit = (maxHeight - 280.dp + overlap).coerceAtLeast(76.dp + textSpace)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(-overlap)) {
            CompetitionStage(state.completedEntries.lastOrNull(), state.profileBelt, state.celebrate, Modifier.weight(1f))
            // 나중에 그리는 흰 시트가 무대 아래 20dp를 덮어, 바닥에서 14dp 띄운 캐릭터의 단면을 가린다.
            Column(Modifier.fillMaxWidth().heightIn(max = sheetLimit)
                .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(horizontal = 20.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.record_saved), style = titleStyle)
                Spacer(Modifier.height(12.dp))
                // 대회 이름은 바뀔 때만 한 줄로 쓰고 부문마다 '도복 -76kg 은메달' 줄을 더한다. 읽을 때는 한 번에(iOS).
                Column(Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val entries = state.completedEntries
                    val titles = entries.map { competitionTitle(it.competitionName.orEmpty(), it.competitionYear) }
                    entries.forEachIndexed { index, entry ->
                        if (index == 0 || titles[index - 1] != titles[index]) Text(titles[index], textAlign = TextAlign.Center)
                        Text(listOf(divisionLabel(entry, false), medalLabel(entry.competitionRank)).distinct()
                            .joinToString(" "), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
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
