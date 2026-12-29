package kr.bjj_oss.profile.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.theme.*

internal data class FavoriteFace(
    val category: String,
    val title: String,
    val pose: Int?,
    val edge: Color,
    val editable: Boolean,
    val categoryStyle: TextStyle,
    val titleStyle: TextStyle,
    val minimumHeightPx: Int,
)

/** 현재 카드 폭과 시스템 글자 크기로 앞면을 미리 측정해 덱 전체에 필요한 최소 높이를 구한다. */
@Composable
internal fun favoriteFace(
    wire: String?, category: String, belt: BELT_RANK?, editable: Boolean, widthPx: Int,
): FavoriteFace {
    val title = stringResource(wire?.let(::styleLabelRes)
        ?: if (editable) R.string.profile_favorite_select else R.string.profile_none)
    val categoryStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
    val nameStyle = TextStyle(fontFamily = CookieRunBlack, fontWeight = FontWeight.Black, fontSize = 15.sp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(wire, category, title, belt, editable, widthPx, nameStyle, categoryStyle, density, measurer) {
        with(density) {
            // 그림과 이름 사이 여백은 세 장이 공유한다. 좁은 창에서는 긴 이름만 먼저 축소한다.
            val available = Constraints(maxWidth = (widthPx - 28.dp.roundToPx()).coerceAtLeast(1))
            var style = nameStyle
            while (style.fontSize > 7.5.sp &&
                measurer.measure(title, style, maxLines = 1, constraints = available).hasVisualOverflow) {
                style = style.copy(fontSize = (style.fontSize.value - 0.5f).sp)
            }
            val labels = measurer.measure(title, style, constraints = available).size.height +
                measurer.measure(category, categoryStyle).size.height
            val edge = when (belt) {
                is BELT_RANK.BLUE -> Color(0xFF2F6BFF)
                is BELT_RANK.PURPLE -> Color(0xFF8A4DFF)
                is BELT_RANK.BROWN -> Color(0xFFA5602F)
                is BELT_RANK.BLACK -> Color(0xFFD7192E)
                else -> Color(0xFFE4E6EE)
            }
            FavoriteFace(category, title, wire?.let { favoritePose(it, belt) }, edge, editable,
                categoryStyle, style, 51.dp.roundToPx() + maxOf(36.dp.roundToPx(), labels))
        }
    }
}

// Android 그래픽 레이어의 원근 카메라는 거리 한 단위를 72px로 투영한다.
// 큰 카드와 작은 카드 모두 설계상의 거리를 먼저 px로 구한 뒤 같은 단위로 변환한다.
internal const val CameraDistanceUnitPx = 72f

private val cardShape = RoundedCornerShape(18.dp)
private val artShape = RoundedCornerShape(14.dp)

@Composable
internal fun FavoriteStyleCard(
    face: FavoriteFace,
    angle: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
) {
    val showBack by remember(angle) { derivedStateOf {
        val degrees = (angle.value % 360f + 360f) % 360f
        degrees > 90f && degrees < 270f
    } }
    Box(modifier) {
        // 깊이 방향의 오프셋을 화면 X축에 투영한다. 정면에서 사라지고 옆으로 설 때 띠 색 두께가 남는다.
        // 둥근 단면을 앞뒤 깊이에 겹쳐 90도 양쪽에서도 회전하는 외곽선을 따라 두께가 보이게 한다.
        for (depthFraction in listOf(-0.5f, 0f, 0.5f)) {
            Spacer(Modifier.matchParentSize().graphicsLayer {
                rotationY = angle.value
                cameraDistance = 4.4f * size.width / CameraDistanceUnitPx
                val depth = maxOf(1.5.dp.toPx(), size.width * 4.6f / 250f)
                translationX = sin(Math.toRadians(angle.value.toDouble())).toFloat() * depth * depthFraction
            }.clip(cardShape).drawBehind { drawRect(edgeColor(face.edge, angle.value)) })
        }
        Canvas(Modifier.matchParentSize()) {
            val depth = maxOf(1.5.dp.toPx(), size.width * 4.6f / 250f)
            val projected = kotlin.math.abs(sin(Math.toRadians(angle.value.toDouble())).toFloat()) * depth
            drawRect(edgeColor(face.edge, angle.value), Offset(center.x - projected / 2, 0f), Size(projected, size.height))
        }
        Box(Modifier.fillMaxSize().graphicsLayer {
            rotationY = angle.value
            cameraDistance = 4.4f * size.width / CameraDistanceUnitPx
            val depth = maxOf(1.5.dp.toPx(), size.width * 4.6f / 250f)
            translationX = sin(Math.toRadians(angle.value.toDouble())).toFloat() * depth *
                (if (showBack) -0.5f else 0.5f)
        }) {
            if (showBack) CardBack(face.category) else FavoriteFront(face)
        }
    }
}

// iOS의 고정 광원과 현재 보이는 옆면 법선으로 띠 색의 밝기와 반사광을 구한다.
private fun edgeColor(base: Color, angle: Float): Color {
    val radians = Math.toRadians(angle.toDouble())
    val sine = sin(radians)
    val x = if (sine < 0) cos(radians) else -cos(radians)
    val z = abs(sine)
    val light = maxOf(0.0, -0.55 * x + 0.76 * z)
    val shine = maxOf(0.0, -0.293 * x + 0.938 * z).pow(14) * minOf(1.0, z * 2)
    return lerp(lerp(base, Color.Black, ((1 - light) * 0.375).toFloat()),
        Color.White, (shine * 0.45).toFloat())
}

@Composable
internal fun FavoriteFront(face: FavoriteFace, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().clip(cardShape).background(Color.White)
        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(artShape).background(CoolGray50),
            contentAlignment = Alignment.Center) {
            if (face.pose != null) {
                Image(painterResource(face.pose), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (face.editable) {
                Text("+", fontFamily = CookieRunBlack, fontSize = 56.sp, color = Color.Black.copy(alpha = 0.12f))
            } else {
                Logo(Color.Black.copy(alpha = 0.12f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.heightIn(min = 36.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(face.category, style = face.categoryStyle, color = Color(0xFF8D8D8D))
            Text(face.title, Modifier.padding(horizontal = 10.dp), style = face.titleStyle,
                textAlign = TextAlign.Center, color = Color(0xFF111111))
        }
    }
}

@Composable
private fun Logo(color: Color) {
    Image(painterResource(R.drawable.my_style_logo), null, Modifier.width(40.dp).aspectRatio(271f / 98f),
        colorFilter = ColorFilter.tint(color))
}

/** 뒷면을 미리 180도 회전해 덱이 닫혔을 때 로고와 분류명이 정방향으로 읽히게 한다. */
@Composable
private fun CardBack(category: String) {
    Box(
        Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.clip(cardShape)
            .background(Color(0xFF232323)),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(Modifier.matchParentSize().padding(5.dp).border(1.dp, Color.White.copy(alpha = 0.17f), artShape))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Logo(Color(0xFFA8A8A8))
            Text(category, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Color.White)
        }
    }
}
