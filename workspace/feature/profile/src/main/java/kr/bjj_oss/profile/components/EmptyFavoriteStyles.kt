package kr.bjj_oss.profile.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.theme.*

/** x는 스테이지 중앙에서 이미지 왼쪽 변까지, y는 스테이지 상단에서 이미지 위쪽 변까지의 회전 전 거리다. */
private data class Decoration(
    val image: Int, val width: Float, val height: Float, val x: Float, val y: Float, val rotation: Float,
)

private val decorations = listOf(
    Decoration(R.drawable.profile_card_style_top_position, 142f, 110.51f, -152.36f, 59f, -16.18f),
    Decoration(R.drawable.profile_card_style_escape_defense, 132.43f, 103.09f, -109.64f, 163.46f, 5.83f),
    Decoration(R.drawable.profile_card_style_arm_lock, 153.67f, 119.60f, -33.49f, 110f, -11.04f),
    Decoration(R.drawable.profile_card_style_guard_position, 151.09f, 117.58f, -2.49f, 26f, 16.33f),
)

/** 최애와 대회 기록이 모두 비었을 때 표시한다. 게스트는 등록 버튼과 버튼 위 간격을 함께 생략한다. */
@Composable
internal fun EmptyFavoriteStyles(showRegister: Boolean, enabled: Boolean, onRegister: () -> Unit) {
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
            // 회전한 장식 네 장이 좁은 창에서도 들어가도록 이미지 크기, 위치, 스테이지 높이에 같은 배율을 적용한다.
            val unit = minOf(1.dp, maxWidth / 330f)
            Box(Modifier.fillMaxWidth().height(unit * 282)) {
                for (card in decorations) {
                    Image(painterResource(card.image), null,
                        Modifier.align(Alignment.TopCenter)
                            .absoluteOffset(x = unit * (card.x + card.width / 2f), y = unit * card.y)
                            .size(unit * card.width, unit * card.height).rotate(card.rotation))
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
