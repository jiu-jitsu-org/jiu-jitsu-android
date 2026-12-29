package kr.bjj_oss.profile.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_RANK_LIST
import kr.bjj_oss.model.BELT_STRIPE
import kr.bjj_oss.model.BELT_STRIPE_LIST
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.components.button.PrimaryButton
import kr.bjj_oss.ui.theme.BeltBlack
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.theme.CoolGray200
import kr.bjj_oss.ui.theme.Red500
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val pickerRanks = BELT_RANK_LIST.asReversed()
private val pickerStripes = BELT_STRIPE_LIST.asReversed()

@Composable
internal fun BeltRankPickerContent(
    rank: BELT_RANK,
    stripe: BELT_STRIPE,
    onRankChange: (BELT_RANK) -> Unit,
    onStripeChange: (BELT_STRIPE) -> Unit,
    onConfirm: () -> Unit,
    showTitle: Boolean,
    modifier: Modifier = Modifier,
) {
    val rankLabels = pickerRanks.map { beltLabel(it) }
    val stripeLabels = pickerStripes.map { stripeLabel(it) }
    val rankTitle = stringResource(R.string.profile_belt_rank_label)
    val stripeTitle = stringResource(R.string.profile_stripe_label)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val selectedStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 24.sp)
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        // 공개 프로필에서는 바깥 시트가 질문을 제목으로 제공하므로 제목의 48dp 공간도 함께 생략한다.
        if (showTitle) Box(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 48.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(stringResource(R.string.profile_belt_label), style = MaterialTheme.typography.titleMedium,
                color = ColorSemantic.Text.TextPrimary)
        }
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(top = 23.dp, bottom = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            fun textWidth(labels: List<String>): Dp = with(density) {
                labels.maxOf { measurer.measure(it, selectedStyle).size.width }.toDp()
            }
            val rankMin = textWidth(rankLabels) + 40.dp // 32 dp artwork slot + 8 dp gap
            val stripeMin = textWidth(stripeLabels)
            val wheelWidth = maxOf(130.dp, rankMin, stripeMin)
            val stacked = maxWidth < rankMin + stripeMin + 8.dp
            val gap = (maxWidth - rankMin - stripeMin).coerceIn(8.dp, 24.dp)
            val stripeWidth = if (stacked) minOf(wheelWidth, maxWidth)
                else minOf(((maxWidth - gap) / 2).coerceIn(stripeMin, wheelWidth), maxWidth - gap - rankMin)
            val rankWidth = if (stacked) minOf(wheelWidth, maxWidth)
                else minOf(wheelWidth, maxWidth - gap - stripeWidth)
            fun textHeight(labels: List<String>, width: Dp): Dp = with(density) {
                val bounds = Constraints(maxWidth = width.roundToPx().coerceAtLeast(1))
                labels.maxOf { measurer.measure(it, selectedStyle, constraints = bounds).size.height }.toDp()
            }
            val rowHeight = maxOf(45.dp, textHeight(rankLabels, rankWidth - 40.dp) + 8.dp,
                textHeight(stripeLabels, stripeWidth) + 8.dp)
            val rankWheel = @Composable {
                BeltWheel(rankTitle, rankLabels, pickerRanks.indexOf(rank), rankWidth, rowHeight,
                    onSelect = { onRankChange(pickerRanks[it]) },
                    icon = { index, selected -> PickerBeltIcon(pickerRanks[index], selected) })
            }
            val stripeWheel = @Composable {
                BeltWheel(stripeTitle, stripeLabels, pickerStripes.indexOf(stripe), stripeWidth, rowHeight,
                    onSelect = { onStripeChange(pickerStripes[it]) })
            }
            if (stacked) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rankTitle, style = MaterialTheme.typography.labelMedium)
                    rankWheel()
                    Text(stripeTitle, style = MaterialTheme.typography.labelMedium)
                    stripeWheel()
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    rankWheel()
                    stripeWheel()
                }
            }
        }
        PrimaryButton(
            text = stringResource(R.string.profile_belt_save),
            textStyle = MaterialTheme.typography.headlineMedium,
            onClick = onConfirm,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)
                .fillMaxWidth().heightIn(min = 51.dp).semantics { role = Role.Button },
            roundedCorner = 12.dp,
        )
    }
}

@Composable
internal fun PickerBeltIcon(rank: BELT_RANK, selected: Boolean) {
    val shape = RoundedCornerShape(if (selected) 2.dp else 1.5.dp)
    val outline = if (rank is BELT_RANK.WHITE) Modifier.border(1.dp, CoolGray200, shape) else Modifier
    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(if (selected) 32.dp else 22.dp, if (selected) 10.dp else 7.dp)
                .clip(shape).background(rank.beltBodyColor()).then(outline),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Spacer(Modifier.padding(end = if (selected) 4.dp else 3.dp)
                .width(if (selected) 8.dp else 7.dp).fillMaxHeight()
                .background(if (rank is BELT_RANK.BLACK) Red500 else BeltBlack))
        }
    }
}

// A drag that starts on a wheel stays there even at the first or last value.
private val wheelScrollBoundary = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(0f, available.y)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(0f, available.y)
}

@Composable
private fun BeltWheel(
    title: String,
    labels: List<String>,
    selected: Int,
    width: Dp,
    rowHeight: Dp,
    onSelect: (Int) -> Unit,
    icon: (@Composable (Int, Boolean) -> Unit)? = null,
) {
    val spacing = 8.dp
    // Restore the selected value, not an offset measured with a previous font or viewport.
    val density = LocalDensity.current
    val stride = with(density) { rowHeight.roundToPx() + spacing.roundToPx() }
    val state = remember(stride) { LazyListState(selected) }
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    var tapScroll by remember(state) { mutableStateOf<Job?>(null) }

    fun selectRow(index: Int) {
        tapScroll?.cancel()
        select(index)
        tapScroll = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val distance = (index - state.firstVisibleItemIndex) * stride - state.firstVisibleItemScrollOffset
            try {
                state.animateScrollBy(distance.toFloat(), tween(300))
            } finally {
                if (tapScroll === coroutineContext[Job]) tapScroll = null
            }
        }
    }

    LaunchedEffect(state) {
        var trackingDrag = false
        snapshotFlow {
            val layout = state.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            val index = layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
            Triple(state.isScrollInProgress, tapScroll?.isActive == true, index)
        }.collect { (moving, tapping, index) ->
            if (!tapping && (moving || trackingDrag) && index != null && index != current) select(index)
            trackingDrag = moving && !tapping
        }
    }

    Box(
        Modifier.width(width).height(rowHeight * 3 + spacing * 2).clearAndSetSemantics {
            contentDescription = title
            stateDescription = labels[selected]
            // Accessibility increments follow domain order (white to black, zero to four).
            progressBarRangeInfo = ProgressBarRangeInfo((labels.lastIndex - selected).toFloat(),
                0f..labels.lastIndex.toFloat(), labels.size - 2)
            setProgress { value ->
                val target = labels.lastIndex - value.roundToInt().coerceIn(labels.indices)
                if (target == selected) false else { selectRow(target); true }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(Modifier.fillMaxWidth().height(rowHeight)
            .background(ColorComponents.Picker.ItemSelectedBg, RoundedCornerShape(10.dp)))
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().nestedScroll(wheelScrollBoundary),
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = rowHeight + spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items(labels.size) { index ->
                val active = selected == index
                Row(
                    Modifier.fillMaxWidth().height(rowHeight).clickable { selectRow(index) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        icon(index, active)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(labels[index], style = MaterialTheme.typography.bodyMedium,
                        fontSize = if (active) 24.sp else 20.sp,
                        color = if (active) ColorComponents.Picker.ItemSelectedText else ColorComponents.Picker.ItemUnSelectedText)
                }
            }
        }
    }
}
