package kr.bjj_oss.profile.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.model.competitionGroups
import kr.bjj_oss.ui.theme.White
import kr.bjj_oss.ui.theme.CoolGray900

@Composable
internal fun PublicProfileContent(
    author: PublicProfile, contentTop: Dp, hasOpenedFavorites: Boolean, onFirstOpen: () -> Unit,
) {
    val profile = author.profile
    val belt = profile.beltRank
    val background = avatarHeaderColor(belt)
    val foreground = if (belt is BELT_RANK.WHITE) CoolGray900 else White
    Column(
        Modifier.fillMaxSize().background(background).padding(top = contentTop)
            .background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth()) {
            ProfileHeaderBackground(belt, author.backgroundPattern, 61.dp, Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                key(author.userId) {
                    val motion = rememberAvatarMotion(rank = belt?.name)
                    AvatarRingFrame(belt, BELT_STRIPE_LIST.indexOf(profile.beltStripe).coerceAtLeast(0), motion) {
                        val fallback = painterResource(R.drawable.profile_avatar)
                        AsyncImage(
                            model = profile.profileImageUrl,
                            contentDescription = stringResource(R.string.public_profile_photo, profile.nickname),
                            modifier = Modifier.size(90.dp).clip(CircleShape),
                            placeholder = fallback, error = fallback, fallback = fallback,
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.matchParentSize().clip(CircleShape).clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClickLabel = stringResource(R.string.avatar_replay),
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClick = motion.replay,
                        ))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (profile.isOwner) Image(painterResource(R.drawable.profile_icon_badge_check_light),
                        stringResource(R.string.profile_verification_approved), Modifier.size(24.dp))
                    Text(profile.nickname, color = foreground, style = MaterialTheme.typography.titleLarge)
                }
                profile.academyName?.takeIf { it.isNotEmpty() }?.let { Text(it, color = foreground) }
            }
        }
        Box(Modifier.fillMaxWidth().drawBehind {
            drawRect(background, size = Size(size.width, size.height / 2))
        }, contentAlignment = Alignment.TopCenter) {
            Surface(modifier = Modifier.widthIn(max = 680.dp).padding(horizontal = 20.dp), shape = RoundedCornerShape(18.dp), tonalElevation = 2.dp) {
                if (belt != null) FilledBeltRow(belt, profile.beltStripe, false, null)
                else Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(40.dp).background(Color.LightGray, RoundedCornerShape(10.dp)))
                    Text(stringResource(R.string.public_profile_no_belt), Modifier.padding(start = 12.dp))
                }
            }
        }
        Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(36.dp)) {
            PublicCompetitions(profile)
            FavoriteStyleDeck(profile, author.userId, hasOpenedBefore = hasOpenedFavorites, onFirstOpen = onFirstOpen, onEdit = null)
        }
    }
}

@Composable
private fun PublicCompetitions(profile: CommunityProfileInfo) {
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.profile_competitions), style = MaterialTheme.typography.titleLarge)
        val medals = profile.medalCount
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(COMPETITION_RANK.GOLD() to medals.gold, COMPETITION_RANK.SILVER() to medals.silver,
                COMPETITION_RANK.BRONZE() to medals.bronze).filter { it.second > 0 }.forEach { (rank, count) ->
                MedalIcon(rank)
                Text(count.toString())
            }
        }
        val groups = remember(profile) { profile.competitions.orEmpty().competitionGroups() }
        if (groups.isEmpty()) Text(stringResource(R.string.public_profile_no_records))
        groups.forEach { group ->
            val multiple = group.entries.size > 1
            val open = group.key in expanded
            val toggle = if (multiple) Modifier.clickable {
                expanded = if (open) expanded - group.key else expanded + group.key
            } else Modifier
            Column(Modifier.fillMaxWidth().then(toggle).padding(vertical = 8.dp)) {
                val first = group.first
                val name = first.competitionName.orEmpty()
                val year = first.competitionYear?.toString().orEmpty()
                Text(if (year.isEmpty() || year in name) name else "$year $name", style = MaterialTheme.typography.titleSmall)
                if (multiple) Text(stringResource(if (open) R.string.profile_collapse else R.string.profile_expand))
                if (!multiple || open) group.entries.forEach { (_, division) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MedalIcon(division.competitionRank)
                        Text(divisionLabel(division), Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}
