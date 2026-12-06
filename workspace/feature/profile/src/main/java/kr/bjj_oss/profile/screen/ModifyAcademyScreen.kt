package kr.bjj_oss.profile.screen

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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.viewmodel.*
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay

private val blue = Color(0xFF0091FF)
private val ink = Color(0xFF292A2E)
private val light = Color(0xFFFAFAFA)
private val semiBold = FontFamily(Font(kr.bjj_oss.ui.R.font.pretendard_semibold))
private val medium = FontFamily(Font(kr.bjj_oss.ui.R.font.pretendard_medium))
private val centered = TextStyle(fontFamily = semiBold, color = ink, textAlign = TextAlign.Center)

@Composable
fun ModifyAcademyScreen(
    modifier: Modifier, padding: PaddingValues, academyName: String = "",
    onCompleted: () -> Unit, onBackClick: () -> Unit,
) {
    val model = hiltViewModel<ModifyAcademyViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val editing = academyName.isNotEmpty()
    val saving = state.saving
    val invalid = state.error != null
    val feedback = state.error ?: R.string.profile_hint_academy
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(academyName, TextRange(academyName.length)))
    }
    var active by rememberSaveable { mutableStateOf(editing) }
    val value = field.text
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = !invalid && !saving
    var autoFocus by rememberSaveable { mutableStateOf(true) }
    fun save(delete: Boolean) {
        if (model.save(field.text, academyName, delete)) {
            autoFocus = false
            focus.clearFocus()
        }
    }
    val submit = { if (enabled) save(false) }
    val complete by rememberUpdatedState(onCompleted)
    val notify = LocalAcademyFeedback.current
    LaunchedEffect(model) {
        model.events.collect {
            if (!it.failed) complete()
            notify(it)
        }
    }
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        if (autoFocus && !saving) requester.requestFocus()
    }
    FoldAwarePane(modifier.fillMaxSize().background(Color.White).padding(padding)
        .consumeWindowInsets(padding).imePadding()) {
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(focus) { detectTapGestures { focus.clearFocus() } },
            contentAlignment = Alignment.TopCenter,
        ) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val gap = (maxHeight - 140.dp - 128.dp * scale).coerceIn(0.dp, 120.dp)
            val compact = maxHeight < 140.dp + 128.dp * scale
            val displaySize = if (maxWidth < 360.dp) 26.sp else 30.sp
            val available = (maxWidth.value.coerceAtMost(560f) - 60f) / scale
            val guideSize = minOf(displaySize.value, available / when (feedback) {
                R.string.profile_academy_error -> 14.5f
                R.string.profile_hint_academy -> 6f
                else -> 9f
            }).coerceAtLeast(10f)
            val display = centered.copy(fontSize = displaySize)
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(if (editing) R.string.profile_academy_edit else R.string.academy_add),
                            Modifier.padding(horizontal = 64.dp),
                            style = centered.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (editing) Box(
                            Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable(enabled = !saving, role = Role.Button) { save(true) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.profile_delete), style = centered.copy(
                                fontFamily = medium, fontSize = 16.sp,
                                color = if (saving) Color(0xFF83868F) else Color(0xFF70737C)))
                        }
                        Box(
                            Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(48.dp)
                                .clickable(role = Role.Button, onClick = onBackClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_academy_back),
                                stringResource(R.string.academy_back),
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
                            maxLines = 2, style = display.copy(fontSize = guideSize.sp, lineHeight = (guideSize * 1.2f + 6.2f).sp),
                        )
                        Spacer(Modifier.height(8.dp))
                        val current = field
                        val scroll = rememberScrollState()
                        LaunchedEffect(scroll.maxValue) {
                            if (field.selection.end == field.text.length) scroll.scrollTo(scroll.maxValue)
                        }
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
                                        model.edited()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                                .then(if (compact) Modifier else Modifier.verticalScroll(scroll))
                                .focusRequester(requester)
                                .onPreviewKeyEvent {
                                    if (it.key == Key.Enter || it.key == Key.NumPadEnter) {
                                        if (it.type == KeyEventType.KeyUp) submit()
                                        true
                                    } else false
                                },
                            enabled = !saving,
                            textStyle = display.copy(color = if (invalid) Color(0xFF9C9EA6) else blue),
                            cursorBrush = SolidColor(if (value.isEmpty()) Color.Transparent else blue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            decorationBox = { editor ->
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    if (value.isEmpty()) {
                                        if (active) EmptyCursor()
                                        else Text(stringResource(R.string.profile_hint_academy),
                                            style = display.copy(color = Color(0xFFC6C6C9)))
                                    }
                                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { editor() }
                                }
                            },
                        )
                    }
                }
                ActionButton(
                    R.string.academy_save,
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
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
    enabled: Boolean,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val transition = updateTransition(enabled to pressed, label = "button")
    val background by transition.animateColor(
        transitionSpec = {
            when {
                initialState.first != targetState.first -> tween(200, easing = EaseInOut)
                else -> tween(100, easing = EaseInOut)
            }
        }, label = "background",
    ) { (available, down) ->
        when {
            !available -> Color(0xFFCECFD1)
            down -> Color(0xFF007BE0)
            else -> blue
        }
    }
    val foreground by animateColorAsState(
        if (!enabled) Color(0xFF83868F) else light,
        tween(200, easing = EaseInOut), label = "label",
    )
    Box(
        modifier.heightIn(min = 56.dp)
            .background(background, RoundedCornerShape(16.dp))
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(label), style = centered.copy(color = foreground, fontSize = 16.sp))
    }
}

private val LocalAcademyFeedback = staticCompositionLocalOf<(AcademyResult) -> Unit> { {} }

@Composable
fun AcademyFeedbackHost(padding: PaddingValues, content: @Composable () -> Unit) {
    var result by remember { mutableStateOf(AcademyResult()) }
    var sequence by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    val show: (AcademyResult) -> Unit = {
        result = it
        visible = it.message != null
        sequence++
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalAcademyFeedback provides show) { content() }
        result.promotion?.let {
            kr.bjj_oss.profile.components.BeltPromotionScreen(it, result.photo, true) { result = AcademyResult() }
        }
        LaunchedEffect(sequence) {
            if (visible) {
                delay(2000)
                visible = false
            }
        }
        val density = LocalDensity.current
        val unit = density.density
        val motion = rememberCoroutineScope().coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor != 0f
        FoldAwarePane(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                val bottom = if (result.failed) minOf(120.dp, (maxHeight - 64.dp).coerceAtLeast(0.dp)) else 24.dp
                AnimatedVisibility(
                    visible, Modifier.padding(bottom = bottom),
                    enter = fadeIn(spring(0.8f, 220f)) + if (motion)
                        slideInVertically(spring(0.8f, 220f)) { (16 * unit).toInt() } +
                            scaleIn(spring(0.8f, 220f), initialScale = .96f, transformOrigin = TransformOrigin(.5f, 1f))
                        else EnterTransition.None,
                    exit = fadeOut(tween(200, easing = EaseIn)) + if (motion)
                        slideOutVertically(tween(200, easing = EaseIn)) { (8 * unit).toInt() }
                        else ExitTransition.None,
                ) {
                    var offset by remember(sequence) { mutableStateOf(Offset.Zero) }
                    val position by animateOffsetAsState(offset, if (offset == Offset.Zero) spring(.8f, 440f) else snap())
                    AnimatedContent(sequence to result, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                        .padding(horizontal = 24.dp).graphicsLayer {
                            translationX = position.x
                            translationY = if (position.y < 0) position.y / 4 else position.y
                            alpha = (1 - position.y / (120 * unit)).coerceIn(.3f, 1f)
                            shape = RoundedCornerShape(20.dp)
                            shadowElevation = 14.dp.toPx()
                        }.background(ink, RoundedCornerShape(20.dp))
                        .pointerInput(sequence) {
                            detectDragGestures(onDragEnd = {
                                if (offset.y > 36 * unit || kotlin.math.abs(offset.x) > 60 * unit) visible = false
                                else offset = Offset.Zero
                            }, onDragCancel = { offset = Offset.Zero }) { change, delta ->
                                change.consume()
                                offset += delta
                            }
                        }.semantics { liveRegion = LiveRegionMode.Polite },
                        transitionSpec = {
                            val curve = CubicBezierEasing(.2f,.8f,.2f,1f)
                            (fadeIn(tween(300, easing = curve)) + slideInVertically(tween(300, easing = curve)) {
                                if (motion) (8 * unit).toInt() else 0
                            }) togetherWith fadeOut(tween(80, easing = EaseOut))
                        },
                    ) { (_, item) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
                            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(20.dp)) {
                                val u = size.width / 20
                                drawCircle(if (item.failed) Color(0xFFFF1D0D) else Color(0xFF5CB8FF), 9*u)
                                fun mark(x: Float,y: Float,a: Float,b: Float) =
                                    drawLine(if (item.failed) light else ink, Offset(x*u,y*u),Offset(a*u,b*u),1.8f*u,StrokeCap.Round)
                                if (item.failed) {
                                    mark(7.2f,7.2f,12.8f,12.8f)
                                    mark(12.8f,7.2f,7.2f,12.8f)
                                } else {
                                    mark(6f,10.3f,8.6f,12.8f)
                                    mark(8.6f,12.8f,14f,7.6f)
                                }
                            }
                            item.message?.let { Text(stringResource(it), Modifier.padding(start = 12.dp),
                                style = TextStyle(fontFamily = medium, color = light, fontSize = 14.sp, lineHeight = 22.6.sp)) }
                        }
                    }
                }
            }
        }
    }
}
