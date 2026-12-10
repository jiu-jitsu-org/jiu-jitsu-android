package kr.bjj_oss.profile.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.style.*
import kr.bjj_oss.profile.components.styleLabelRes
import kr.bjj_oss.profile.model.MyStyleSection
import kr.bjj_oss.profile.viewmodel.ModifyMyStyleViewModel
import kr.bjj_oss.ui.belt.FoldAwarePane
import kr.bjj_oss.ui.belt.rememberBeltMotionEnabled
import kr.bjj_oss.ui.components.button.PrimaryButton

@Composable
fun ModifyMyStyleScreen(
    modifier: Modifier, padding: PaddingValues, type: String,
    onCompleteClick: () -> Unit, onBackClick: () -> Unit,
    onSectionChanged: (String) -> Unit = {},
) {
    val model = hiltViewModel<ModifyMyStyleViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val complete by rememberUpdatedState(onCompleteClick)
    LaunchedEffect(type) { model.initialize(type) }
    // 화면 기록 section은 보이는 단계(첫 설정은 포지션 → 기술 → 서브미션으로 바뀐다).
    // 처음 그릴 때부터 알린다 — 준비(프로필 응답) 전에는 연 단계로, 앱의 화면 기록이 기다리지 않게.
    val section by rememberUpdatedState(onSectionChanged)
    LaunchedEffect(type, state.ready, state.page) {
        section(if (state.ready) MyStyleSection.of(state.page) else MyStyleSection.initial(type))
    }
    LaunchedEffect(model) {
        model.events.collect {
            Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show()
            complete()
        }
    }
    val back = { model.back(onBackClick) }
    BackHandler(onBack = back)
    val belt = velvetBelt(state.belt)
    val motion by rememberBeltMotionEnabled()
    val category = stringResource(listOf(R.string.profile_position, R.string.profile_technique,
        R.string.profile_submission)[state.page])
    Box(modifier.fillMaxSize().background(Color(0xFF140A22))) {
        VelvetBackdrop(belt, motion)
        // 배경은 양쪽으로 펼치되 조작 영역은 시스템 인셋 안의 연속된 한쪽 창에 배치한다.
        FoldAwarePane(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 600.dp).fillMaxSize().clipToBounds(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp)) {
                        IconButton(onClick = back, enabled = !state.saving, modifier = Modifier.align(Alignment.CenterStart)) {
                            Image(painterResource(kr.bjj_oss.ui.R.drawable.ic_gray_left_back_button),
                                stringResource(R.string.profile_back), Modifier.size(36.dp))
                        }
                        Text(stringResource(R.string.profile_favorite_title, category), Modifier.align(Alignment.Center),
                            color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        if (type == "all") {
                            val shape = RoundedCornerShape(50)
                            Box(Modifier.align(Alignment.CenterEnd).clip(shape).background(Color(0x7314092A))
                                .border(1.dp, Color.White.copy(alpha = .18f), shape)
                                .clickable(enabled = !state.saving) {
                                    Toast.makeText(context, R.string.profile_style_skip_message, Toast.LENGTH_SHORT).show()
                                    onBackClick()
                                }.heightIn(min = 32.dp).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.public_profile_later), color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (state.ready) key(state.page) {
                            val height = minOf(450.dp, maxWidth * 1.53f, (maxHeight - 175.dp).coerceAtLeast(270.dp))
                            StylePicker(category, state.page, state.selected, belt, height, maxHeight,
                                motion, !state.saving, model::select)
                        } else if (state.error) {
                            TextButton(onClick = { model.initialize(type) }) {
                                Text(stringResource(R.string.profile_load_error) + " · " + stringResource(R.string.profile_retry), color = Color.White)
                            }
                        } else CircularProgressIndicator()
                        if (state.ready && state.error) Text(stringResource(R.string.profile_style_save_failed),
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp)
                                .background(Color(0xEE232323), RoundedCornerShape(12.dp)).padding(12.dp), color = Color.White)
                    }
                    PrimaryButton(stringResource(R.string.profile_style_done, category), onClick = model::completeSelection,
                        enabled = state.ready && !state.saving, modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 20.dp).padding(bottom = 8.dp).heightIn(min = 51.dp))
                }
            }
        }
    }
}

@Composable
private fun StylePicker(category: String, page: Int, wire: String?, belt: VelvetBelt, height: Dp,
    viewport: Dp, motion: Boolean, enabled: Boolean, onSelect: (String?) -> Unit) {
    val options = remember(page) { VelvetStyle.entries.filter { it.page == page } }
    val selected = options.find { it.name == wire }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val slots = remember { mutableMapOf<VelvetStyle?, Offset>() }
    var center by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val slotWidths = remember { mutableMapOf<VelvetStyle?, Dp>() }
    var slotWidth by remember { mutableStateOf(55.dp) }
    val choose: (VelvetStyle?) -> Unit = {
        // 같은 루트 좌표계에서 탭 순간의 위치를 동결한다. 줄 스크롤과 접힘 이후에도 다시 측정된다.
        origin = (slots[it] ?: center) - center
        slotWidth = slotWidths[it] ?: 55.dp
        onSelect(it?.name)
    }
    var pulse by remember(selected) { mutableIntStateOf(0) }
    var highlighted by remember(selected) { mutableStateOf(false) }
    val hint = stringResource(R.string.profile_style_pick_hint)
    val view = LocalView.current
    LaunchedEffect(pulse, selected) {
        if (pulse > 0) {
            highlighted = true
            delay(1200)
            highlighted = false
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(maxOf(height + 55.dp, viewport - 120.dp)).onGloballyPositioned {
            center = it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
        }, contentAlignment = Alignment.Center) {
            VelvetStage(options, selected, category, belt, height, motion, enabled, origin, slotWidth, choose) {
                pulse++
                view.announceForAccessibility(hint)
            }
        }
        val emphasis by animateFloatAsState(if (highlighted && motion) 1.08f else 1f,
            tween(if (highlighted) 200 else 300), label = "line scale")
        Row(Modifier.fillMaxWidth().heightIn(min = 120.dp).graphicsLayer { scaleX = emphasis; scaleY = emphasis }
            .horizontalScroll(rememberScrollState()).padding(horizontal = 36.dp).padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Bottom) {
            (listOf(null) + options).forEach { style ->
                val active = style == selected
                val fraction by animateFloatAsState(if (active) 1f else 0f, spring(.7f, 440f), label = "chip size")
                val opacity by animateFloatAsState(if (active || highlighted) 1f else .3f, tween(200), label = "chip opacity")
                val shape = RoundedCornerShape((14.4f + fraction * 4.89f).dp)
                val label = stringResource(style?.shortTitle ?: R.string.profile_none)
                val full = stringResource(style?.let { styleLabelRes(it.name) } ?: R.string.profile_none)
                Box(Modifier.size((55 + 18.53f * fraction).dp, (65 + 23 * fraction).dp)
                    .onGloballyPositioned {
                        slots[style] = it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
                        slotWidths[style] = with(density) { it.size.width.toDp() }
                    }
                    .alpha(opacity).clip(shape).background(if (style == null) Color(0xFF232323) else Color.White)
                    .border(1.dp, Color.White.copy(alpha = .2f), shape)
                    .selectable(active, enabled = enabled, onClick = { choose(style) }), contentAlignment = Alignment.TopCenter) {
                    Text(label, color = if (style == null) Color.White else Color(0xFF111111),
                        modifier = Modifier.padding(top = (14.7f + fraction * 5.3f).dp).semantics { contentDescription = full },
                        fontSize = 16.sp, fontFamily = androidx.compose.ui.text.font.FontFamily(
                            androidx.compose.ui.text.font.Font(kr.bjj_oss.ui.R.font.cookie_run_black)))
                }
            }
        }
    }
}
