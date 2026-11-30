package kr.bjj_oss.profile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.components.button.PrimaryButton
import kr.bjj_oss.ui.theme.BrandBlue
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.theme.CoolGray200

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HeaderPatternDialog(
    rank: BELT_RANK, current: String?, enabled: Boolean,
    onApply: (HeaderPattern) -> Unit, onDismiss: () -> Unit,
) {
    val state = rememberStandardBottomSheetState(initialValue = SheetValue.Hidden, skipHiddenState = false)
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            try {
                state.hide()
                dismiss()
            } finally {
                closing = false
            }
        }
    }
    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            Spacer(Modifier.matchParentSize().clickable(interactionSource = null, indication = null, onClick = ::close)
                .clearAndSetSemantics {})
            ProfilePane(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    BottomSheetScaffold(
                        scaffoldState = rememberBottomSheetScaffoldState(state),
                        sheetPeekHeight = minOf(343.dp, maxHeight), sheetMaxWidth = 600.dp,
                        containerColor = Color.Transparent, sheetContainerColor = ColorSemantic.Surface.SurfaceContainer,
                        sheetDragHandle = {
                            Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                                Spacer(Modifier.size(48.dp, 4.dp).background(CoolGray200, RoundedCornerShape(50)))
                            }
                        },
                        sheetContent = {
                            HeaderPatternSheet(rank, current, enabled && !closing) {
                                onApply(it)
                                close()
                            }
                        },
                    ) {}
                }
            }
        }
        LaunchedEffect(state) {
            if (state.currentValue == SheetValue.Hidden) state.partialExpand()
        }
        LaunchedEffect(state) {
            snapshotFlow { state.currentValue }.dropWhile { it == SheetValue.Hidden }.first { it == SheetValue.Hidden }
            if (!closing) dismiss()
        }
    }
}

@Composable
private fun HeaderPatternSheet(rank: BELT_RANK, current: String?, enabled: Boolean, onApply: (HeaderPattern) -> Unit) {
    var selection by rememberSaveable { mutableStateOf(HeaderPattern.from(current)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.BottomStart) {
            Text(stringResource(R.string.profile_pick_pattern), style = MaterialTheme.typography.titleMedium.copy(fontFamily = headerFont))
        }
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderPattern.entries.forEach { pattern ->
                val selected = pattern == selection
                val shape = RoundedCornerShape(12.dp)
                Column(Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { selection = pattern },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(104.dp).clip(shape).background(avatarHeaderColor(rank))
                        .then(if (selected) Modifier.border(2.dp, BrandBlue, shape) else Modifier)) {
                        PatternTiles(rank, pattern, 20.8.dp, .5f, Modifier.matchParentSize())
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.heightIn(min = 20.dp), contentAlignment = Alignment.Center) {
                        HeaderSingleLine(stringResource(pattern.label), MaterialTheme.typography.labelMedium.copy(
                            fontFamily = headerFont, color = if (selected) BrandBlue else ColorSemantic.Text.TextSecondary,
                        ))
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton(
            text = stringResource(R.string.profile_pattern_apply), onClick = { onApply(selection) }, enabled = enabled,
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontFamily = headerFont),
            modifier = Modifier.fillMaxWidth().heightIn(min = 51.dp), roundedCorner = 12.dp,
        )
        Spacer(Modifier.height(24.dp))
    }
}
