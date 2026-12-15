package kr.bjj_oss.nickname.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first
import kr.bjj_oss.ui.belt.FoldAwarePane
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kr.bjj_oss.ui.showProfileSuspensionToast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.nickname.*
import kr.bjj_oss.nickname.R
import kr.bjj_oss.nickname.model.NicknameRejection
import kr.bjj_oss.nickname.model.NickNameState

/**
 * 가입 만료나 결과 불확실로 재인증이 필요하면 안내 후 [onBackClick]으로 로그인 화면에 돌아간다.
 * 사용자가 그만두기를 확정하면 [onAbandon]을 호출한다. 앱 시작 로그인은 기본값으로 로그인 화면에
 * 돌아가고, 웹·설정에서 연 로그인 창은 이 콜백을 재정의해 창 전체를 닫는다.
 */
@Composable
fun NickNameScreen(
    modifier: Modifier, padding: PaddingValues, isMarketingAgree: Boolean,
    isShowBackArrowIcon: Boolean = true, goHome: () -> Unit,
    initialNickname: String? = null, onBackClick: () -> Unit = {}, analyticsEntry: String = "launch",
    onAbandon: () -> Unit = onBackClick,
) {
    Box(modifier.fillMaxSize().background(Color.White).padding(padding).consumeWindowInsets(padding).safeDrawingPadding()) {
        NicknameContent(isMarketingAgree, isShowBackArrowIcon, goHome, initialNickname, onBackClick, analyticsEntry, onAbandon)
    }
}

@Composable
private fun NicknameContent(isMarketingAgree: Boolean, isShowBackArrowIcon: Boolean, goHome: () -> Unit,
    initialNickname: String?, onBackClick: () -> Unit, analyticsEntry: String, onAbandon: () -> Unit) {
    val modifier = Modifier.fillMaxSize()
    val padding = PaddingValues(0.dp)
    if (initialNickname != null) {
        val model = hiltViewModel<EditNicknameViewModel>()
        LaunchedEffect(initialNickname) { model.initialize(initialNickname) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val complete by rememberUpdatedState(goHome)
        LaunchedEffect(model) {
            model.events.collect { result ->
                complete()
                when (result) {
                    EditNicknameResult.Updated -> Toast.makeText(context, R.string.nickname_updated, Toast.LENGTH_SHORT).show()
                    is EditNicknameResult.Suspended -> context.showProfileSuspensionToast(result.suspension)
                    EditNicknameResult.Unchanged -> Unit
                }
            }
        }
        val saving = state.busy && state.checked != null
        NicknameForm(
            editing = true,
            value = state.input,
            onInput = model::input,
            feedback = state.rejection?.messageRes ?: if (state.networkError) R.string.nickname_network_error
            else if (state.checked == state.input)
                R.string.nickname_title_duplicate_success else R.string.nickname_edit_prompt,
            invalid = state.rejection != null,
            saving = saving,
            onSubmit = model::submit,
            onBack = onBackClick,
        )
    } else {
        val model = hiltViewModel<NickNameViewModel>()
        val submitting by model.submitting.collectAsStateWithLifecycle()
        val state by model.validateNickNameState.collectAsStateWithLifecycle()
        val error by model.errorUiState.collectAsStateWithLifecycle()
        var value by rememberSaveable { mutableStateOf("") }
        var completedName by rememberSaveable { mutableStateOf<String?>(null) }
        val fallback = stringResource(R.string.signup_user)
        val success = state as? NickNameState.Succeed
        LaunchedEffect(success) {
            if (success != null) completedName = success.nickname ?: fallback
        }
        val name = completedName ?: success?.nickname ?: fallback.takeIf { success != null }
        kr.bjj_oss.ui.ScreenExposure(if (name == null) "signup_nickname" else "signup_complete", onVisible = model::recordScreen)
        if (name != null) {
            FoldAwarePane(modifier) { SignupComplete(modifier, padding, name, goHome) }
            return
        }
        val context = LocalContext.current
        LaunchedEffect(state) {
            (state as? NickNameState.Restart)?.let {
                Toast.makeText(context, it.messageRes, Toast.LENGTH_LONG).show()
                onBackClick()
            }
        }
        var confirmExit by rememberSaveable { mutableStateOf(false) }
        val focus = LocalFocusManager.current
        var leaving by rememberSaveable { mutableStateOf(false) }
        val requestExit = {
            if (!submitting && !leaving) {
                focus.clearFocus()
                confirmExit = true
            }
        }
        BackHandler { if (confirmExit) confirmExit = false else requestExit() }
        LaunchedEffect(error) {
            error?.let { notice ->
                focus.clearFocus()
                Toast.makeText(context, notice.message(context), Toast.LENGTH_LONG).show()
                model.consumeFailure()
            }
        }
        val dialog = remember { MutableTransitionState(false) }
        dialog.targetState = confirmExit
        val modal = confirmExit || !dialog.isIdle || leaving
        // 뒤로 누르면 먼저 확인창을 띄운다. 그만두기를 확정하고 창의 닫힘 애니메이션까지 끝나야 이탈을 알린다.
        LaunchedEffect(leaving, dialog.isIdle) {
            if (leaving && dialog.isIdle) onAbandon()
        }
        NicknameForm(
            editing = false,
            value = value,
            onInput = {
                value = it
                model.onAction(NickNameAction.InitNickNameState)
            },
            feedback = when (val feedbackState = state) {
                NickNameState.ValidationSuccess -> R.string.nickname_title_duplicate_success
                is NicknameRejection -> feedbackState.messageRes
                else -> R.string.nickname_title_default
            },
            invalid = state is NicknameRejection,
            saving = submitting,
            onSubmit = {
                model.onAction(
                    if (state == NickNameState.ValidationSuccess)
                        NickNameAction.SignUp(value, isMarketingAgree, analyticsEntry)
                    else NickNameAction.ValidateNickName(value)
                )
            },
            onBack = requestExit.takeIf { isShowBackArrowIcon },
            modal = modal,
        )
        AnimatedVisibility(
            visibleState = dialog,
            enter = fadeIn(tween(200, easing = EaseInOut)),
            exit = fadeOut(tween(200, easing = EaseInOut)),
        ) {
            ExitConfirmation(
                onExit = {
                    if (confirmExit) {
                        model.abandonSignup()
                        leaving = true
                        confirmExit = false
                    }
                },
                onContinue = { confirmExit = false },
            )
        }
    }
}

private val blue = Color(0xFF0091FF)
private val ink = Color(0xFF292A2E)
private val light = Color(0xFFFAFAFA)
private val semiBold = FontFamily(Font(kr.bjj_oss.ui.R.font.pretendard_semibold))
private val medium = FontFamily(Font(kr.bjj_oss.ui.R.font.pretendard_medium))
private val centered = TextStyle(fontFamily = semiBold, color = ink, textAlign = TextAlign.Center)

@Composable
private fun NicknameForm(
    editing: Boolean,
    value: String,
    onInput: (String) -> Unit,
    feedback: Int,
    invalid: Boolean,
    saving: Boolean,
    onSubmit: () -> Unit,
    onBack: (() -> Unit)?,
    modal: Boolean = false,
) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = !invalid && !saving
    val submit = { if (enabled && !modal) onSubmit() }
    LaunchedEffect(lifecycle, modal) {
        if (!modal) {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            requester.requestFocus()
        }
    }
    FoldAwarePane(Modifier.fillMaxSize().then(if (modal) Modifier.clearAndSetSemantics {} else Modifier)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(focus) { detectTapGestures { focus.clearFocus() } },
            contentAlignment = Alignment.TopCenter,
        ) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val gap = (maxHeight - 140.dp - 128.dp * scale).coerceIn(0.dp, 120.dp)
            val displaySize = if (maxWidth < 360.dp) 26.sp else 30.sp
            val display = centered.copy(fontSize = displaySize)
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
                        if (editing) Text(
                            stringResource(R.string.nickname_edit),
                            Modifier.padding(horizontal = 64.dp),
                            style = centered.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (onBack != null) Box(
                            Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(48.dp)
                                .clickable(enabled = !modal, role = Role.Button, onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_nickname_arrow_left),
                                stringResource(R.string.nickname_back),
                                Modifier.size(36.dp).background(Color(0xFFE6F5FF), RoundedCornerShape(10.dp))
                                    .padding(6.dp),
                                tint = blue,
                            )
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp)) {
                        Spacer(Modifier.height(gap))
                        Text(
                            stringResource(feedback),
                            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            style = display.copy(lineHeight = (displaySize.value * 1.2f + 6.2f).sp),
                        )
                        Spacer(Modifier.height(8.dp))
                        var active by rememberSaveable { mutableStateOf(value.isNotEmpty()) }
                        var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                            mutableStateOf(TextFieldValue(value, TextRange(value.length)))
                        }
                        val current = if (field.text == value) field
                            else TextFieldValue(value, TextRange(value.length))
                        BasicTextField(
                            value = current,
                            onValueChange = { next ->
                                val selection = current.selection
                                if ('\n' in next.text && next.text ==
                                    value.replaceRange(selection.min, selection.max, "\n")
                                ) {
                                    submit()
                                } else {
                                    val clean = next.withoutLineFeeds()
                                    field = clean
                                    if (clean.text != value) {
                                        active = true
                                        onInput(clean.text)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(requester),
                            readOnly = saving || modal,
                            textStyle = display.copy(color = if (invalid) Color(0xFF9C9EA6) else blue),
                            cursorBrush = SolidColor(if (value.isEmpty()) Color.Transparent else blue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            decorationBox = { editor ->
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    if (value.isEmpty()) {
                                        if (active) EmptyCursor()
                                        else Text(stringResource(R.string.nickname_hint_default),
                                            style = display.copy(color = Color(0xFFC6C6C9)))
                                    }
                                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { editor() }
                                }
                            },
                        )
                    }
                }
                ActionButton(
                    if (editing) R.string.nickname_save else kr.bjj_oss.ui.R.string.common_confirm,
                    Modifier.fillMaxWidth().padding(12.dp),
                    submit, enabled = enabled,
                )
            }
        }
    }
}

private fun TextFieldValue.withoutLineFeeds(): TextFieldValue {
    if ('\n' !in text) return this
    fun offset(index: Int) = index - text.take(index).count { it == '\n' }
    fun remap(range: TextRange) = TextRange(offset(range.start), offset(range.end))
    return copy(
        text = text.replace("\n", ""),
        selection = remap(selection),
        composition = composition?.let(::remap),
    )
}

@Composable
private fun EmptyCursor() {
    val opacity = rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1000
                0f at 0 using EaseInOut
                1f at 100
                1f at 500 using EaseInOut
                0f at 600
            },
            initialStartOffset = StartOffset(500),
        ),
        label = "opacity",
    )
    Spacer(Modifier.size(2.dp, 36.dp).background(blue.copy(alpha = opacity.value)))
}

@Composable
private fun ActionButton(
    label: Int, modifier: Modifier, onClick: () -> Unit,
    enabled: Boolean = true, dialog: Boolean = false, neutral: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val transition = updateTransition(enabled to pressed, label = "button")
    val background by transition.animateColor(
        transitionSpec = {
            when {
                dialog -> tween(150, easing = EaseOut)
                initialState.first != targetState.first -> tween(200, easing = EaseInOut)
                else -> tween(100, easing = EaseInOut)
            }
        }, label = "background",
    ) { (available, down) ->
        when {
            !available -> Color(0xFFCECFD1)
            neutral -> if (down) Color(0xFFD7D8D9) else Color(0xFFE6E7E8)
            down -> Color(0xFF007BE0)
            else -> blue
        }
    }
    val foreground by animateColorAsState(
        if (!enabled) Color(0xFF83868F) else if (neutral) ink else light,
        tween(200, easing = EaseInOut), label = "label",
    )
    Box(
        modifier.heightIn(min = if (dialog) 51.dp else 56.dp)
            .background(background, RoundedCornerShape(if (dialog) 15.dp else 16.dp))
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(label), style = centered.copy(color = foreground, fontSize = 16.sp))
    }
}

@Composable
private fun ExitConfirmation(onExit: () -> Unit, onContinue: () -> Unit) {
    val title = stringResource(R.string.signup_exit_question)
    FoldAwarePane(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
        .pointerInput(Unit) { detectTapGestures {} }.semantics { paneTitle = title }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 27.5.dp)
                    .background(light, RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(title, style = TextStyle(color = ink, fontFamily = semiBold, fontSize = 20.sp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.signup_exit_description),
                    style = TextStyle(color = Color(0xFF70737C), fontFamily = medium,
                        fontSize = 16.sp, lineHeight = 23.sp))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(R.string.signup_exit, Modifier.weight(1f).fillMaxHeight(),
                        onExit, dialog = true, neutral = true)
                    ActionButton(R.string.signup_continue, Modifier.weight(1f).fillMaxHeight(),
                        onContinue, dialog = true)
                }
            }
        }
    }
}
