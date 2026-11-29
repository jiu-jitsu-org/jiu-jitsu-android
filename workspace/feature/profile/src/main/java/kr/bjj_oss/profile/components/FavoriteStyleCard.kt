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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
    val colors: BeltCardColors,
    val categoryStyle: TextStyle,
    val titleStyle: TextStyle,
    val minimumHeightPx: Int,
)

/** 현재 카드 폭과 시스템 글자 크기로 앞면을 미리 측정해 덱 전체에 필요한 최소 높이를 구한다. */
@Composable
internal fun favoriteFace(
    wire: String?, category: String, belt: BELT_RANK?, editable: Boolean, widthPx: Int,
): FavoriteFace {
    val empty = wire == null
    val title = stringResource(when (wire) {
        null -> if (editable) R.string.profile_unspecified else R.string.profile_favorite_unselected
        "ESCAPES" -> R.string.profile_style_escape_title
        else -> styleLabelRes(wire)
    })
    val typography = MaterialTheme.typography
    val categoryStyle = if (empty) typography.bodySmall else typography.labelSmall.copy(fontSize = 11.sp)
    val nameStyle = if (empty) typography.headlineMedium else TextStyle(
        fontFamily = CookieRunBlack, fontWeight = FontWeight.Black, fontSize = 15.sp, textAlign = TextAlign.Center,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(wire, category, title, belt, widthPx, nameStyle, categoryStyle, density, measurer) {
        with(density) {
            val padding = if (empty) 12.dp else 6.dp
            val available = Constraints(maxWidth = (widthPx - 2 * padding.roundToPx()).coerceAtLeast(1))
            // 이름이 두 줄을 넘으면 기본 크기의 70%까지 줄인다. 그래도 넘치면 남은 줄까지 최소 높이에 반영한다.
            var style = nameStyle
            while (!empty && style.fontSize > 10.5.sp &&
                measurer.measure(title, style, maxLines = 2, constraints = available).hasVisualOverflow) {
                style = style.copy(fontSize = (style.fontSize.value - 0.5f).sp)
            }
            val nameHeight = measurer.measure(title, style, constraints = available).size.height
            val labelHeight = measurer.measure(category, categoryStyle, constraints = available).size.height
            val fixedHeight = if (empty) {
                2 * 12.dp.roundToPx() + 36.dp.roundToPx() + 12.dp.roundToPx() + 2.dp.roundToPx()
            } else {
                6.dp.roundToPx() + 10.dp.roundToPx() + 32.dp.roundToPx()
            }
            FavoriteFace(category, title, wire?.let { favoritePose(it, belt) }, StyleCardColors.forBelt(belt),
                categoryStyle, style, fixedHeight + labelHeight + nameHeight)
        }
    }
}

private val cardShape = RoundedCornerShape(24.dp)

@Composable
internal fun FavoriteStyleCard(
    face: FavoriteFace,
    angle: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
) {
    // 목표 각도 대신 현재 프레임의 각도로 면을 고른다. 90도와 270도 경계에서는 앞면을 그린다.
    val showBack by remember(angle) { derivedStateOf {
        val degrees = (angle.value % 360f + 360f) % 360f
        degrees > 90f && degrees < 270f
    } }
    Box(modifier.graphicsLayer {
        rotationY = angle.value
        cameraDistance = (2.5f * size.width).coerceAtLeast(1f)
    }) {
        if (showBack) CardBack(face.category)
        else if (face.pose == null) {
            Column(Modifier.fillMaxSize().background(White, cardShape).clip(cardShape).padding(12.dp)) {
                Spacer(Modifier.size(36.dp).background(CoolGray50, RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(12.dp))
                Text(face.category, style = face.categoryStyle, color = CoolGray300)
                Spacer(Modifier.height(2.dp))
                Text(face.title, style = face.titleStyle, color = CoolGray900)
            }
        } else {
            Column(
                Modifier.fillMaxSize().background(face.colors.background, cardShape).clip(cardShape)
                    .padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(painterResource(face.pose), null, Modifier.fillMaxWidth().weight(1f), contentScale = ContentScale.Fit)
                Text(face.category, style = face.categoryStyle, color = face.colors.category)
                Text(face.title, style = face.titleStyle, color = face.colors.title)
            }
        }
    }
}

/** 뒷면을 미리 180도 회전해 덱이 닫혔을 때 로고와 분류명이 정방향으로 읽히게 한다. */
@Composable
private fun CardBack(category: String) {
    Box(
        Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.clip(cardShape)
            .background(StyleCardColors.back).border(1.dp, StyleCardColors.outline, cardShape),
        contentAlignment = Alignment.Center,
    ) {
        val letter = painterResource(R.drawable.my_style_back_letter)
        Canvas(Modifier.fillMaxSize()) {
            // S 무늬의 확대율은 원본 827×972 카드 대비 가로·세로 배율 중 큰 값으로 계산한다.
            val scale = maxOf(size.width / 827f, size.height / 972f) * 10.49f * 0.62f
            val letterSize = Size(85.94f * scale, 97.18f * scale)
            rotate(-30.3f, center) {
                val topLeft = center - Offset(letterSize.width / 2f, letterSize.height / 2f)
                translate(topLeft.x, topLeft.y) { with(letter) { draw(letterSize) } }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Image(painterResource(R.drawable.my_style_logo), null, Modifier.width(40.dp).aspectRatio(271f / 98f))
            Text(category, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = WhiteOpacity80)
        }
    }
}
