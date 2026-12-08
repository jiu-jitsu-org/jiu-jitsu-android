package kr.bjj_oss.profile.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.CommunityProfileInfo
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.belt.rememberBeltMotionEnabled
import kr.bjj_oss.ui.theme.CoolGray900
import kotlin.math.roundToInt

private data class Slot(val route: String, val label: Int, val selection: String?)

/** 열린 카드를 누르면 [onEdit]에 분류를 전달한다. 읽기 전용 프로필은 null을 전달해 다시 덮을 수 있다. */
@Composable
internal fun FavoriteStyleDeck(
    profile: CommunityProfileInfo,
    profileId: Int?,
    hasOpenedBefore: Boolean,
    onFirstOpen: () -> Unit,
    onEdit: ((String) -> Unit)?,
    enabled: Boolean = true,
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val slots = listOf(
        Slot("position", R.string.profile_position, profile.favoritePosition?.name),
        Slot("technique", R.string.profile_technique, profile.favoriteTechnique?.name),
        Slot("submission", R.string.profile_submission, profile.favoriteSubmission?.name),
    )
    // 계정 ID가 프로필보다 늦게 도착할 수 있다. 첫 ID는 현재 덱에 연결하고 계정이 바뀔 때 열림 상태를 초기화한다.
    var owner by rememberSaveable { mutableStateOf(profileId) }
    val currentOwner = profileId ?: owner
    var isOpen by rememberSaveable { mutableStateOf(false) }
    if (currentOwner != owner) {
        if (owner != null) isOpen = false
        owner = currentOwner
    }
    // 펼치는 중에는 이동 전 위치의 연속 탭이 다른 분류를 열지 않게 한다.
    var openedAt by remember(currentOwner) { mutableStateOf<Long?>(null) }
    val allEmpty = slots.all { it.selection == null }
    val showsOpen = isOpen || allEmpty
    val motionEnabled by rememberBeltMotionEnabled()
    val motion = rememberFavoriteStyleMotion(isOpen, allEmpty, motionEnabled, active && !hasOpenedBefore)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.profile_favorites), style = MaterialTheme.typography.titleSmall, color = CoolGray900)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val gap = with(density) { 8.dp.toPx() }
            val width = ((constraints.maxWidth - 2 * gap) / 3f).coerceAtLeast(0f)
            val cards = slots.map { slot ->
                favoriteFace(slot.selection, stringResource(slot.label), profile.beltRank, onEdit != null, width.roundToInt())
            }
            // 세 카드 중 가장 많은 세로 공간이 필요한 앞면을 기준으로 높이를 맞춘다. 접힌 위치도 같은 높이를 사용한다.
            val height = maxOf(width * 972f / 827f, cards.maxOf { it.minimumHeightPx }.toFloat())
            Layout(content = {
                cards.forEachIndexed { index, card ->
                    val clickable = enabled && (!allEmpty || onEdit != null)
                    val hint = stringResource(when {
                        !showsOpen -> R.string.profile_favorite_open
                        onEdit != null -> R.string.profile_favorite_choose
                        else -> R.string.profile_favorite_close
                    })
                    val label = if (showsOpen) stringResource(
                        R.string.profile_favorite_card_front, card.category,
                        slots[index].selection?.let { stringResource(styleLabelRes(it)) } ?: card.title
                    ) else stringResource(R.string.profile_favorite_card_back, card.category)
                    // 탭 시점은 시스템 시각 변경의 영향을 받지 않는 경과 시간으로 비교한다.
                    val input = if (!clickable) Modifier else Modifier.clickable(
                        interactionSource = null, indication = null, role = Role.Button, onClickLabel = hint,
                    ) {
                        when {
                            !(isOpen || allEmpty) -> {
                                isOpen = true
                                openedAt = android.os.SystemClock.elapsedRealtime()
                                onFirstOpen()
                            }
                            openedAt?.let { android.os.SystemClock.elapsedRealtime() - it < 600L } == true -> Unit
                            onEdit != null -> {
                                isOpen = true
                                onEdit(slots[index].route)
                            }
                            else -> isOpen = false
                        }
                    }
                    FavoriteStyleCard(card, motion.angle[index], Modifier.graphicsLayer {
                        val lift = if (index == 2) motion.lift.value else 0f
                        val closedRotation = if (index == 1) 7.5f else -21f
                        rotationZ = closedRotation * (1f - motion.spread[index].value) + 3f * lift
                        scaleX = 1f + 0.04f * lift
                        scaleY = scaleX
                        translationY = -0.06f * height * lift
                    }.then(input).clearAndSetSemantics { contentDescription = label })
                }
            }) { measurables, bounds ->
                val cardSize = Constraints.fixed(width.roundToInt(), height.roundToInt())
                val cardsMeasured = measurables.map { it.measure(cardSize) }
                val stageHeight = height * (1.22f - 0.22f * motion.spread[0].value)
                layout(bounds.maxWidth, stageHeight.roundToInt()) {
                    cardsMeasured.forEachIndexed { index, card ->
                        val progress = motion.spread[index].value
                        // place는 좌상단이 기준이다. iOS의 카드 중심 좌표에서 카드 반 폭과 반 높이를 뺀 값을 보간한다.
                        val closedX = (0.08f + index * 0.63f) * width
                        val closedY = (if (index == 1) 0.155f else 0.07f) * height
                        val openX = index * (width + gap)
                        card.place(
                            (closedX + (openX - closedX) * progress).roundToInt(),
                            (closedY * (1f - progress)).roundToInt(),
                        )
                    }
                }
            }
        }
    }
}
