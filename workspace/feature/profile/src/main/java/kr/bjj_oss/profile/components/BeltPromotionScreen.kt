package kr.bjj_oss.profile.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kr.bjj_oss.model.BELT_STRIPE_LIST
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.BeltPromotion
import kr.bjj_oss.ui.belt.rememberBeltMotionEnabled
import kr.bjj_oss.ui.belt.rememberBeltTime
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.theme.CoolGray25
import kr.bjj_oss.ui.theme.TrueWhite

@Composable
internal fun BeltPromotionScreen(
    promotion: BeltPromotion,
    photoUrl: String?,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    // Keep the same one-shot timeline when another destination temporarily obscures MY.
    var presented by rememberSaveable { mutableStateOf(false) }
    if (!visible && !presented) return
    val motion by rememberBeltMotionEnabled()
    val time = rememberBeltTime(enabled = motion && visible, limit = PromotionEnd)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(visible) {
        if (visible && !presented) {
            presented = true
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }
    var closing by rememberSaveable { mutableStateOf(false) }
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(closing) {
        if (closing) {
            if (motion && visible) opacity.animateTo(0f, tween(250))
            onDismiss()
        }
    }
    if (!visible) return

    val elapsed = { if (motion) time.value else PromotionEnd }
    val rank = beltLabel(promotion.rank)
    val title = if (promotion.rankChanged) stringResource(R.string.profile_belt_promotion_rank, rank)
        else stringResource(R.string.profile_belt_promotion_stripe, rank, stripeLabel(BELT_STRIPE_LIST[promotion.stripes]))
    val closeLabel = stringResource(R.string.profile_belt_promotion_close)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ProfilePane(Modifier.fillMaxSize().graphicsLayer {
            alpha = opacity.value * (elapsed() / 0.5f).coerceIn(0f, 1f)
        }.background(CoolGray25)) {
            var stageOrigin by remember { mutableStateOf(Offset.Zero) }
            var ringInRoot by remember { mutableStateOf(Offset.Unspecified) }
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .onGloballyPositioned { stageOrigin = it.positionInRoot() }
                    .drawBehind {
                        if (ringInRoot != Offset.Unspecified && size.width > 0f) {
                            drawRect(Brush.radialGradient(listOf(TrueWhite, CoolGray25),
                                center = ringInRoot - stageOrigin, radius = size.width * 0.7f))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val diameter = minOf(168.dp, maxWidth)
                Column(
                    Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight).padding(vertical = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(title, Modifier.padding(horizontal = 20.dp).semantics { heading() },
                        style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center,
                        color = ColorSemantic.Text.TextPrimary)
                    Spacer(Modifier.height(36.dp))
                    Box(
                        Modifier.size(diameter).onGloballyPositioned {
                            ringInRoot = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                        }.graphicsLayer {
                            val scale = promotionScale(elapsed(), promotion.burstTime)
                            scaleX = scale
                            scaleY = scale
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(diameter * (135f / 168f)).clip(CircleShape).background(TrueWhite),
                            contentAlignment = Alignment.Center) {
                            Icon(painterResource(kr.bjj_oss.ui.R.drawable.ic_profile_default), null,
                                Modifier.size(minOf(64.dp, diameter * 0.6f)), tint = ColorSemantic.Icon.IconSubtle)
                            if (photoUrl != null && (photoUrl.startsWith("https://") || photoUrl.startsWith("http://"))) {
                                AsyncImage(photoUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                        Canvas(Modifier.fillMaxSize()) { drawPromotionRing(promotion, elapsed()) }
                    }
                }
                if (motion) Canvas(Modifier.matchParentSize()) {
                    if (ringInRoot != Offset.Unspecified) {
                        drawPromotionConfetti(ringInRoot - stageOrigin, promotion.rank.beltBodyColor(), elapsed() - promotion.burstTime)
                    }
                }
                val closeEnabled by remember(motion) { derivedStateOf { !motion || time.value >= 0.5f } }
                val ink = ColorSemantic.Icon.IconPrimary
                IconButton(
                    onClick = { closing = true },
                    enabled = closeEnabled && !closing,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp)
                        .size(48.dp).semantics { contentDescription = closeLabel },
                ) {
                    Canvas(Modifier.size(18.dp)) {
                        drawLine(ink, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
    }
}
