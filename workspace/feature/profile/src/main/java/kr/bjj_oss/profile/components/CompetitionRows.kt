package kr.bjj_oss.profile.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.CompetitionGroup
import kr.bjj_oss.ui.theme.BeltBlack
import kr.bjj_oss.ui.theme.CoolGray200
import kr.bjj_oss.ui.theme.Red500

/** '대회 기록' 옆 금 · 은 · 동 개수(0개는 뺀다). MY와 공개 프로필이 같이 쓴다. */
@Composable
internal fun MedalCounts(count: MedalCount) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            COMPETITION_RANK.GOLD() to count.gold,
            COMPETITION_RANK.SILVER() to count.silver,
            COMPETITION_RANK.BRONZE() to count.bronze
        ).filter { it.second > 0 }.forEach { (rank, total) ->
            val description = stringResource(R.string.profile_medal_count, medalLabel(rank), total)
            Row(Modifier.clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                MedalIcon(rank, Modifier.size(16.dp))
                Text(total.toString())
            }
        }
    }
}

/**
 * 대회 한 줄(iOS CompetitionRowView). 부문이 여럿이면 줄을 눌러 펼친다.
 * [onEntry]가 없으면 읽기 전용(공개 프로필): 줄 끝 ›가 없고 부문 줄은 눌리지 않는다.
 * [trailing]은 순서 바꾸기 중 손잡이(MY)처럼 줄 끝을 바꿀 때만 준다.
 */
@Composable
internal fun CompetitionGroupRow(
    group: CompetitionGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEntry: ((IndexedValue<CompetitionInfo>) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val multiple = group.entries.size > 1
    val editable = onEntry != null
    val expansion = stringResource(if (expanded) R.string.profile_collapse else R.string.profile_expand)
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled && (multiple || editable)) {
                    if (multiple) onToggle() else onEntry?.invoke(group.entries.first())
                }
                .semantics { if (multiple) stateDescription = expansion }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompetitionBeltMark(group.belt)
            Column(Modifier.weight(1f)) {
                // 고정은 핀 아이콘 없이 굵은 이름으로만 보인다(iOS). 읽을 때는 고정됨을 붙인다.
                val name = group.first.competitionName.orEmpty()
                val pinnedLabel = stringResource(R.string.record_pinned)
                Text(
                    name,
                    // 말줄임은 배치에만 적용한다. TalkBack에는 고정 여부와 관계없이 원문을 전달한다.
                    Modifier.clearAndSetSemantics {
                        contentDescription = if (group.pinned) "$name, $pinnedLabel" else name
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (group.pinned) FontWeight.SemiBold else null,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (multiple) stringResource(
                            R.string.profile_division_count,
                            group.entries.size,
                            group.first.competitionYear ?: 0
                        )
                        else listOf(
                            divisionLabel(group.first, false),
                            group.first.competitionYear?.toString()
                        ).filterNotNull().joinToString(" · "),
                        // 요약이 길어도 펼침 표시가 차지할 폭을 먼저 남긴다.
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                    // 여러 부문 줄은 부가 줄 옆 작은 꺾쇠로 펼침 상태를 보인다(아래 / 위).
                    if (multiple) Icon(
                        painterResource(kr.bjj_oss.ui.R.drawable.ic_arow_right), null,
                        Modifier.size(12.dp).rotate(if (expanded) -90f else 90f),
                    )
                }
            }
            if (!expanded) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val medals = group.entries.filter {
                    it.value.competitionRank !is COMPETITION_RANK.PARTICIPATION && it.value.competitionRank != null
                }
                if (medals.isEmpty()) MedalIcon(COMPETITION_RANK.PARTICIPATION())
                else medals.sortedBy { medalOrder(it.value.competitionRank) }
                    .forEach { MedalIcon(it.value.competitionRank, Modifier.size(22.dp)) }
            }
            // 줄 끝: 손잡이가 오면 그것, 눌러서 시트가 뜨는 줄은 ›, 펼치는 줄은 자리만 비운다. 읽기 전용은 자리도 없다.
            if (trailing != null) trailing()
            else if (editable) Icon(
                painterResource(kr.bjj_oss.ui.R.drawable.ic_arow_right), null,
                Modifier.size(18.dp).alpha(if (multiple) 0f else 1f),
            )
        }
        AnimatedVisibility(expanded,
            enter = expandVertically(tween(500)),
            exit = shrinkVertically(tween(500))) {
            Column(Modifier.padding(bottom = if (editable) 0.dp else 6.dp)) {
                val mixedBelts = group.entries.map { it.value.belt }.distinct().size > 1
                group.entries.sortedBy { medalOrder(it.value.competitionRank) }.forEach { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (onEntry != null) Modifier.clickable(enabled = enabled) { onEntry(entry) } else Modifier)
                            // 누르는 줄이면 손가락에 걸리게 위아래를 넓힌다(읽기만 하는 곳은 촘촘히, iOS).
                            .padding(start = 36.dp, end = 16.dp)
                            .padding(vertical = if (editable) 12.dp else 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            divisionLabel(entry.value, mixedBelts), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        MedalIcon(entry.value.competitionRank, Modifier.size(22.dp))
                        if (editable) Icon(
                            painterResource(kr.bjj_oss.ui.R.drawable.ic_arow_right), null,
                            Modifier.padding(start = 8.dp).size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompetitionBeltMark(belt: BELT_RANK?) {
    val size = Modifier.size(8.dp, 24.dp)
    // 미입력은 흰 띠와 구분한다. 빈 자리만 남겨 이름을 정렬하고 읽기 항목도 만들지 않는다.
    if (belt == null) {
        Spacer(size)
        return
    }

    val shape = RoundedCornerShape(2.dp)
    val outline = if (belt is BELT_RANK.WHITE) Modifier.border(1.dp, CoolGray200, shape) else Modifier
    val label = stringResource(R.string.profile_competition_belt_description, beltLabel(belt))
    Box(
        size.clip(shape).background(belt.beltBodyColor()).then(outline)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.BottomCenter,
    ) {
        // 실제 띠처럼 끝단 아래에 바탕색 2dp를 남긴다. 검은 띠의 끝단만 빨간색이다.
        Spacer(Modifier.padding(bottom = 2.dp).fillMaxWidth().height(7.dp)
            .background(if (belt is BELT_RANK.BLACK) Red500 else BeltBlack))
    }
}

private fun medalOrder(rank: COMPETITION_RANK?) = when (rank) {
    is COMPETITION_RANK.GOLD -> 0; is COMPETITION_RANK.SILVER -> 1; is COMPETITION_RANK.BRONZE -> 2; else -> 3
}
