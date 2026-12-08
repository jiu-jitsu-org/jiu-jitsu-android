package kr.bjj_oss.profile.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import kr.bjj_oss.model.BELT_RANK
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.theme.*

private data class Decoration(
    val wire: String, val category: Int, val belt: BELT_RANK, val x: Int, val y: Int, val rotation: Float,
)

private val decorations = listOf(
    Decoration("TOP", R.string.profile_position, BELT_RANK.BLUE(), -96, 100, -14f),
    Decoration("ESCAPES", R.string.profile_technique, BELT_RANK.BLACK(), 96, 96, 12f),
    Decoration("ARM_LOCKS", R.string.profile_submission, BELT_RANK.PURPLE(), 4, 168, -4f),
)

/** 최애와 대회 기록이 모두 비었을 때 표시한다. 게스트는 등록 버튼과 버튼 위 간격을 함께 생략한다. */
@Composable
internal fun EmptyFavoriteStyles(showRegister: Boolean, belt: BELT_RANK?, enabled: Boolean, onRegister: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.profile_style_empty_title), style = MaterialTheme.typography.titleSmall,
            color = CoolGray900, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.profile_style_empty_body), style = MaterialTheme.typography.bodyMedium,
            color = CoolGray500, textAlign = TextAlign.Center)
        if (showRegister) {
            Spacer(Modifier.height(24.dp))
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val color by animateColorAsState(if (pressed) StyleCardColors.registerPressed else Blue50,
                tween(150, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)), label = "register")
            Box(Modifier.heightIn(min = 38.dp).background(color, RoundedCornerShape(10.dp))
                .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onRegister)
                .padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.profile_style_register), style = MaterialTheme.typography.headlineMedium,
                    color = BrandBlue)
            }
        }
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 회전한 장식의 전체 폭(340dp)을 기준으로 커버 화면에서만 크기와 중심 좌표를 함께 줄인다.
            val unit = minOf(1.dp, maxWidth / 340f)
            val width = unit * 118
            val height = width * (972f / 827f)
            val widthPx = with(LocalDensity.current) { 118.dp.roundToPx() }
            Box(Modifier.fillMaxWidth().height(unit * 282).clearAndSetSemantics { }) {
                for (card in decorations) {
                    val face = favoriteFace(card.wire, stringResource(card.category), belt ?: card.belt, false, widthPx)
                    // 기준 크기로 그린 뒤 글자와 여백까지 같이 축소한다.
                    Box(Modifier.align(Alignment.TopCenter)
                        .absoluteOffset(x = unit * card.x, y = unit * card.y - height / 2)
                        .size(width, height), contentAlignment = Alignment.Center) {
                        FavoriteFront(face, Modifier.requiredSize(118.dp, 118.dp * (972f / 827f))
                            .graphicsLayer {
                                scaleX = unit.value
                                scaleY = unit.value
                                rotationZ = card.rotation
                            }.shadow(2.dp, RoundedCornerShape(18.dp)))
                    }
                }
            }
        }
    }
}

/** 첫 프로필 응답을 기다리는 동안 빈 프로필 등록 안내가 먼저 나타나는 것을 막는다. */
@Composable
internal fun FavoriteStylePlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.size(88.dp, 20.dp).background(CoolGray50, RoundedCornerShape(50)))
        Spacer(Modifier.fillMaxWidth().height(120.dp).background(CoolGray50, RoundedCornerShape(16.dp)))
    }
}
