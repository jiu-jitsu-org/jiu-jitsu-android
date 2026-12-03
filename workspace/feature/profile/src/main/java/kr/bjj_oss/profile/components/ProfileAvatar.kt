package kr.bjj_oss.profile.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_STRIPE_LIST
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.ImageOperation
import kr.bjj_oss.profile.model.ProfileUiState
import kr.bjj_oss.ui.theme.*
import kotlin.math.PI
import kotlin.math.roundToInt

internal fun avatarHeaderColor(rank: BELT_RANK?) = when (rank) {
    is BELT_RANK.WHITE -> Color(0xFFF7F8F8)
    is BELT_RANK.BLUE -> BrandBlue
    null -> Blue300
    else -> rank.beltBodyColor()
}

@Composable
internal fun ProfileAvatar(
    state: ProfileUiState,
    motion: AvatarMotion,
    onEdit: () -> Unit,
    onDisplayed: (String, Long?, String) -> Unit,
) {
    val belt = state.community?.beltRank
    val stripe = state.community?.beltStripe
    val label = when {
        belt == null -> stringResource(R.string.avatar_photo)
        stripe == null -> stringResource(R.string.avatar_with_belt, beltLabel(belt))
        else -> stringResource(R.string.avatar_with_stripes, beltLabel(belt), stripeLabel(stripe))
    }
    val deleting = state.imageOperation == ImageOperation.DELETE
    val preview = state.avatarPreview.takeUnless { deleting }
    val busy = deleting || (state.imageOperation == ImageOperation.UPLOAD && preview != null)
    val busyFraction by animateFloatAsState(if (busy) 1f else 0f, tween(200, easing = AvatarEaseInOut), label = "avatarBusy")
    val url = state.avatarUrl
    val fileId = state.user?.profileImageFileId
    var lastDisplayed by remember(state.avatarSession) { mutableStateOf<String?>(null) }
    val hasPhoto = !deleting && (preview != null || (url != null && url == lastDisplayed))

    AvatarRingFrame(belt, BELT_STRIPE_LIST.indexOf(stripe).coerceAtLeast(0), motion) {
        // Sibling hit targets keep the camera and replay as independent TalkBack actions.
        Spacer(Modifier.matchParentSize().clip(CircleShape).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClickLabel = stringResource(R.string.avatar_replay), onClick = motion.replay,
        ).semantics { contentDescription = label })
        Box(Modifier.size(90.dp).clip(CircleShape).background(White), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().alpha(1f - .4f * busyFraction), contentAlignment = Alignment.Center) {
                if (url != null) key(state.avatarSession, url, fileId) {
                    val context = LocalContext.current
                    val request = remember(context, url, fileId) {
                        ImageRequest.Builder(context).data(url).crossfade(false).apply {
                            if (fileId != null) {
                                memoryCacheKey("$url#$fileId")
                                diskCacheKey("$url#$fileId")
                            }
                        }.build()
                    }
                    var ready by remember { mutableStateOf(false) }
                    if (!ready) AvatarPlaceholder()
                    AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        onSuccess = { ready = true; lastDisplayed = url },
                        onError = { ready = false })
                    LaunchedEffect(ready, state.imageOperation, preview) {
                        if (ready && preview != null && state.imageOperation == null) onDisplayed(url, fileId, preview)
                    }
                } else AvatarPlaceholder()
                if (deleting) Box(Modifier.fillMaxSize().background(White), contentAlignment = Alignment.Center) {
                    AvatarPlaceholder()
                } else if (preview != null) {
                    AsyncImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            if (busyFraction > 0f) Box(
                Modifier.fillMaxSize().alpha(busyFraction).background(Color.Black.copy(alpha = .18f)),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(Modifier.size(22.dp), color = White, strokeWidth = 2.dp) }
            if (!state.isGuest) {
                val editLabel = stringResource(R.string.avatar_edit)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp)
                    .alpha(1f - .4f * busyFraction)
                    .clickable(enabled = !state.busy, role = Role.Button, onClick = onEdit)
                    .semantics { contentDescription = editLabel }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(26.dp).background(if (hasPhoto) BlackOpacity40 else CoolGray75),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.profile_icon_camera), null, Modifier.size(16.dp),
                            tint = if (hasPhoto) White else CoolGray500)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AvatarRingFrame(belt: BELT_RANK?, stripes: Int, motion: AvatarMotion, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(112.dp).graphicsLayer {
        scaleX = motion.frame.value.scale
        scaleY = scaleX
    }, contentAlignment = Alignment.Center) {
        content()
        AvatarRing(belt, stripes, motion)
    }
}

@Composable
private fun AvatarPlaceholder() {
    Icon(painterResource(R.drawable.my_profile_placeholder), null, Modifier.size(64.dp), tint = CoolGray100)
}

@Composable
private fun AvatarRing(belt: BELT_RANK?, stripes: Int, motion: AvatarMotion) {
    Canvas(Modifier.size(112.dp)) {
        val radius = 52.5.dp.toPx()
        val stroke = Stroke(7.dp.toPx())
        val origin = center - Offset(radius, radius)
        val diameter = Size(radius * 2, radius * 2)
        fun arc(color: Color, start: Float, sweep: Float) =
            drawArc(color, start, sweep, false, origin, diameter, style = stroke)
        rotate(motion.frame.value.angle) {
            if (belt == null) {
                val periods = (2 * PI * radius / 12.dp.toPx()).roundToInt()
                val period = 360f / periods
                repeat(periods) { arc(CoolGray200, it * period, period / 2) }
            } else {
                val white = belt is BELT_RANK.WHITE
                val halo = if (white) Color(0xFF282A30).copy(alpha = .168f) else TrueWhite.copy(alpha = .7f)
                drawCircle(halo, 52.dp.toPx(), style = Stroke(14.dp.toPx()))
                drawCircle(if (white) TrueWhite else avatarHeaderColor(belt), radius, style = stroke)
                arc(if (belt is BELT_RANK.BLACK) Red500 else Black, 23f, 44f)
                val mark = (3.5.dp.toPx() / radius * 180 / PI).toFloat()
                repeat(stripes) { i ->
                    val middle = 45f + (i - (stripes - 1) / 2f) * mark * 2.4f
                    arc(TrueWhite, middle - mark / 2, mark)
                }
            }
        }
    }
}
