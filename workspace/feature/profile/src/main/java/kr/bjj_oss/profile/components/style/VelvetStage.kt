package kr.bjj_oss.profile.components.style

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.CameraDistanceUnitPx
import kr.bjj_oss.profile.components.styleLabelRes
import kotlin.math.*

private val spinEase = CubicBezierEasing(.33f, 1f, .68f, 1f)
private val introEase = Easing { 1f - (1f - it).pow(3) }

@Composable
internal fun VelvetBackdrop(belt: VelvetBelt, motion: Boolean) {
    val time = if (motion) rememberInfiniteTransition(label = "velvet backdrop") else null
    val drift = time?.animateFloat(0f, 1f, infiniteRepeatable(tween(22000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val light = time?.animateFloat(0f, 360f, infiniteRepeatable(tween(40000, easing = LinearEasing)), label = "hologram")
    Box(Modifier.fillMaxSize().clipToBounds()) {
        Image(painterResource(belt.stage), null, Modifier.fillMaxSize().graphicsLayer {
            val t = drift?.value ?: 0f
            scaleX = 1.12f * (1.04f + .08f * t)
            scaleY = scaleX
            translationX = size.width * 1.12f * (-.015f + .035f * t)
            translationY = size.height * 1.12f * (.01f - .03f * t)
        }, contentScale = ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.radialGradient(listOf(belt.glow.copy(alpha = .19f), Color.Transparent), Offset.Zero, size.maxDimension))
            rotate(light?.value ?: 0f) {
                drawCircle(Brush.sweepGradient(listOf(Color(0x1AFF7AD9), Color(0x147AD7FF),
                    Color(0x0FB8FF9A), Color(0x17FFD27A), Color(0x1CC08BFF), Color(0x1AFF7AD9))),
                    radius = size.maxDimension)
            }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .5f))))
        }
    }
}

@Composable
internal fun VelvetStage(options: List<VelvetStyle>, selected: VelvetStyle?, category: String, belt: VelvetBelt,
    height: Dp, motion: Boolean, enabled: Boolean, origin: Offset, slotWidth: Dp,
    choose: (VelvetStyle) -> Unit, hint: () -> Unit) {
    val initial = remember { selected }
    var changed by remember { mutableStateOf(false) }
    LaunchedEffect(selected) { if (initial != selected) changed = true }
    val width = height * (250f / 450)
    // 빈 상태 경계에서만 무대를 교체한다. 스타일끼리의 전환은 기존 슬롯들의 스프링이 담당한다.
    AnimatedContent(targetState = selected != null, contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(), transitionSpec = {
            if (!motion) fadeIn(tween(200)) togetherWith fadeOut(tween(200))
            else (slideIn(spring(.85f, 170f)) { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) } +
                scaleIn(spring(.85f, 170f), initialScale = slotWidth / width) + fadeIn(tween(250))) togetherWith
                (scaleOut(tween(300), targetScale = .9f) + fadeOut(tween(300)))
        }, label = "empty selection") { populated ->
        var last by remember { mutableStateOf(selected ?: options.first()) }
        if (populated && selected != null) SideEffect { last = selected }
        val current = if (populated) selected ?: last else null
        val target = options.indexOf(current)
        val slot by animateFloatAsState(target.toFloat(), spring(.72f, 110f), label = "slot")
        val intro = remember { populated && initial != null && !changed }
        val progress = remember { Animatable(if (motion) 0f else 1f) }
        var fresh by remember { mutableStateOf(true) }
        var entering by remember { mutableStateOf(intro) }
        val glow = remember { Animatable(.85f) }
        LaunchedEffect(target, motion) {
            entering = fresh && intro
            fresh = false
            if (motion) {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(if (entering) 1600 else 950, easing = LinearEasing))
            } else progress.snapTo(1f)
        }
        LaunchedEffect(target, motion) {
            glow.snapTo(if (motion) .85f else .45f)
            if (motion && populated) kotlinx.coroutines.delay(120)
            glow.animateTo(.45f, tween(600))
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // 벨트 광원 자체의 불투명도(40%)에 선택 전환 애니메이션을 곱한다.
            Canvas(Modifier.size(width * 1.6f, height * 1.1f)) {
                drawOval(Brush.radialGradient(listOf(belt.glow.copy(alpha = .4f * glow.value), Color.Transparent), radius = size.minDimension * .55f))
            }
            val indices = if (populated) options.indices else -1..-1
            for (index in indices) {
                val distance = if (populated) index - slot else 0f
                if (abs(distance) > 2f) continue
                key(index) {
                    val active = target == index
                    val item = options.getOrNull(index)
                    val t = progress.value
                    val ease = if (entering) introEase.transform(t) else spinEase.transform(t)
                    val lift = if (active && populated && !entering) sin(PI * t).toFloat() else 0f
                    val depth = 1100f / (1100f + abs(distance) * 210 - lift * 40)
                    val scale = depth * (1 + .05f * lift) * (if (active && entering) .35f + .65f * ease else 1f)
                    val spread = if (!active && entering) 1 + 1.4f * (1 - introEase.transform(((t - .25f) / .75f).coerceIn(0f, 1f))) else 1f
                    val x = width * (292f / 250) * distance * depth * spread
                    val y = height / 450 * ((if (active && entering) 160 * (1 - ease) else 0f) - lift * 10 - 29.5f * (1 - depth))
                    val opacity = when {
                        !entering -> 1f
                        active -> min(1f, t * 3)
                        else -> ((t - .25f) * 2).coerceIn(0f, 1f)
                    }
                    val introAngle = if (active) -(if (entering) 720 else 360) * (1 - ease) else 0f
                    val tilt = -distance.coerceIn(-1.3f, 1.3f) * 32
                    val ready = enabled && (active || !entering || t >= 1f)
                    RotatingSlot(item, belt, category, width, height, active, motion && active && populated && t >= 1f,
                        ready, introAngle + tilt, distance, Modifier.zIndex(10 - abs(distance)).offset(x, y)
                            .graphicsLayer { alpha = opacity; scaleX = scale; scaleY = scale },
                        onTap = { if (item == null) hint() else choose(item) },
                        onSwipe = { step -> options.getOrNull(target + step)?.let(choose) })
                }
            }
        }
    }
}

@Composable
private fun RotatingSlot(item: VelvetStyle?, belt: VelvetBelt, category: String, width: Dp, height: Dp,
    active: Boolean, cruising: Boolean, enabled: Boolean, baseAngle: Float, distance: Float,
    modifier: Modifier, onTap: () -> Unit, onSwipe: (Int) -> Unit) {
    var angle by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(20f) }
    var direction by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var travel by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cruising, paused, dragging, active) {
        if (!active) {
            paused = false
            animate(angle, round(angle / 360) * 360, animationSpec = tween(350)) { value, _ -> angle = value }
            angle = 0f
        } else if (paused && !dragging) {
            animate(angle, round(angle / 180) * 180, animationSpec = tween(500, easing = introEase)) { value, _ -> angle = value }
        } else if (cruising && !dragging) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // 복귀 직후의 큰 시간차가 회전 점프로 이어지지 않도록 dt를 제한한다.
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceIn(0f, .05f)
                last = now
                speed += (direction * 20 - speed) * min(1f, dt * 3)
                angle = (angle + speed * dt) % 360
            }
        }
    }
    val flipLabel = stringResource(R.string.profile_flip)
    val flip = { paused = true; angle = (round(angle / 180) + 1) * 180f }
    val rotation = angle + baseAngle
    val cosine = cos(rotation * PI / 180).toFloat()
    val shape = RoundedCornerShape(width * .152f)
    Box(modifier.size(width, height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.align(Alignment.BottomCenter).offset(y = height * .055f)
            .size(width * (.35f + .65f * abs(cosine)), height * .04f)) {
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent), radius = size.width / 2))
        }
        Box(Modifier.fillMaxSize().draggable(rememberDraggableState { px ->
            travel += px / density
            if (active) angle += px / density * .75f
        }, Orientation.Horizontal, enabled = enabled && item != null, onDragStarted = {
            dragging = true; travel = 0f
        }, onDragStopped = { velocity ->
            dragging = false
            if (active) {
                speed = (velocity / density * .75f).coerceIn(-1440f, 1440f)
                if (abs(speed) > 60) direction = sign(speed)
                paused = false
            } else if (abs(travel) > 30) onSwipe(if (travel < 0) 1 else -1)
        }).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled) {
            if (!active || item == null) onTap() else if (!cruising) flip() else paused = !paused
        }.semantics {
            if (active && item != null && enabled) customActions = listOf(CustomAccessibilityAction(flipLabel) { flip(); true })
        }) {
            // 깊이 방향 간격은 회전하면 화면에서 sin(각도)에 비례한 가로 간격이 된다.
            // 같은 둥근 윤곽을 앞뒤로 벌리고, 정확히 90도에서 면적이 0이 되는 틈은 중앙 띠로 채운다.
            val projectedDepth = width * .0184f * sin(rotation * PI / 180).toFloat()
            for (layer in -1..1) {
                Spacer(Modifier.matchParentSize().graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 1100.dp.toPx() / CameraDistanceUnitPx
                    translationX = projectedDepth.toPx() * layer / 2
                }.background(belt.edge, shape))
            }
            Spacer(Modifier.align(Alignment.Center).width(abs(projectedDepth.value).dp)
                .fillMaxHeight().background(belt.edge))
            Box(Modifier.fillMaxSize().graphicsLayer {
                rotationY = rotation
                cameraDistance = 1100.dp.toPx() / CameraDistanceUnitPx
                translationX = projectedDepth.toPx() * (if (cosine < 0) -.5f else .5f)
                this.shape = shape
                clip = true
            }.graphicsLayer { rotationY = if (cosine < 0) 180f else 0f }) {
                VelvetFace(item, belt, category, width, height, item == null || cosine < 0)
                Canvas(Modifier.fillMaxSize()) {
                    val shine = (1 - abs(cosine)) * .23f
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = shine), Color.Transparent)))
                    drawRect(Color(0xFFE9E4F5).copy(alpha = min(1f, abs(distance)) * .38f))
                }
            }
        }
    }
}

@Composable
private fun VelvetFace(item: VelvetStyle?, belt: VelvetBelt, category: String, width: Dp, height: Dp, back: Boolean) {
    val scale = width.value / 250
    val title = stringResource(when (item) {
        null -> R.string.profile_favorite_select
        VelvetStyle.ESCAPES -> R.string.profile_style_escape_title
        else -> styleLabelRes(item.name)
    })
    val font = FontFamily(Font(kr.bjj_oss.ui.R.font.cookie_run_black))
    Box(Modifier.fillMaxSize().background(if (back) Color(0xFF232323) else Color.White), contentAlignment = Alignment.TopCenter) {
        if (!back && item != null) {
            Image(painterResource(item.artwork(belt)), null, Modifier.padding(top = 5.dp * scale)
                .size(240.dp * scale).clip(RoundedCornerShape(33.dp * scale)), contentScale = ContentScale.Crop)
            Column(Modifier.fillMaxSize().padding(top = height * .544f).padding(horizontal = width * .072f),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                // 제목이 두 줄이어도 설명의 공간을 확보한다. 실제 그려질 폭·높이에서만 축소한다.
                CardText(title, (29 * scale).sp, 1.12f, Color(0xFF111111),
                    Modifier.heightIn(max = height * .16f), font, 2)
                Spacer(Modifier.height(12.dp * scale))
                CardText(stringResource(item.description), (12.5f * scale).sp, 1.44f, Color.DarkGray)
            }
        } else {
            if (item != null) {
                val bounds = item.characterBounds
                val side = min(310 / (bounds[2] - bounds[0]), 340 / (bounds[3] - bounds[1])).dp * scale
                Image(painterResource(item.artwork(belt)), null, Modifier.align(Alignment.Center)
                    .offset(x = side * (.5f - (bounds[0] + bounds[2]) / 2), y = side * (.5f - (bounds[1] + bounds[3]) / 2))
                    .requiredSize(side).alpha(.25f).drawWithContent {
                        drawContent()
                        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xFF232323)), radius = size.minDimension * .42f))
                    }, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
            } else Text("+", Modifier.align(Alignment.Center), color = Color.White.copy(alpha = .14f), fontSize = (96 * scale).sp)
            Box(Modifier.fillMaxSize().padding(12.dp * scale).border(1.5.dp * scale, Color.White.copy(alpha = .17f), RoundedCornerShape(28.dp * scale)))
            CardText(category, (16 * scale).sp, 1.15f, Color.Gray,
                Modifier.padding(top = height * .098f).heightIn(max = height * .062f), maxLines = 1)
            CardText(title, (30 * scale).sp, 1.2f, Color.White,
                Modifier.padding(top = height * .16f).padding(horizontal = width * .064f)
                    .heightIn(max = height * .22f), font, 2)
            Image(painterResource(R.drawable.my_style_logo), null, Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 34.dp * scale).size(56.dp * scale, 20.dp * scale), colorFilter = ColorFilter.tint(Color.LightGray))
        }
    }
}

// em 줄 높이는 자동 축소된 글자 크기를 따라간다. 고정 sp 줄 높이를 쓰면 큰 글자 설정에서
// 글리프만 작아지고 줄 사이 공간은 그대로 남아 여러 줄 설명이 카드 아래로 밀릴 수 있다.
@Composable
private fun CardText(text: String, size: TextUnit, leading: Float, color: Color,
    modifier: Modifier = Modifier, font: FontFamily? = null, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, style = TextStyle(color = color, fontFamily = font, fontSize = size,
        lineHeight = leading.em, textAlign = TextAlign.Center), maxLines = maxLines,
        autoSize = TextAutoSize.StepBased(size * .35f, size, .25.sp))
}
