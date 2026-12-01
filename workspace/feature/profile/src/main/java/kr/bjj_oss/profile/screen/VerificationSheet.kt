package kr.bjj_oss.profile.screen

import android.content.*
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.ProfileSubmit
import kr.bjj_oss.profile.model.ProfileUiState
import kr.bjj_oss.ui.theme.*

private fun submissionDay(raw: String?): String? {
    val value = raw?.trim()?.replace(' ', 'T') ?: return null
    val seoul = ZoneId.of("Asia/Seoul")
    val day = try {
        OffsetDateTime.parse(value).atZoneSameInstant(seoul).toLocalDate()
    } catch (_: DateTimeException) {
        try {
            LocalDateTime.parse(value).toLocalDate()
        } catch (_: DateTimeException) {
            runCatching { LocalDate.parse(value) }.getOrNull()
        }
    }
    return day?.format(DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN))
}

internal fun openVerificationMail(context: Context, address: String): String {
    val subject = Uri.encode(context.getString(R.string.cert_mail_subject))
    return try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address?subject=$subject")))
        "opened"
    } catch (_: ActivityNotFoundException) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Email", address))
        Toast.makeText(context, R.string.cert_mail_copied, Toast.LENGTH_SHORT).show()
        "copied"
    }
}

@Composable
internal fun VerificationSheet(
    state: ProfileUiState, photo: String?, onPick: () -> Unit, onSubmit: () -> Unit,
    onClose: () -> Unit, onContact: (String) -> Unit, contact: String? = "jiujitsulab.team@gmail.com",
) {
    val record = state.user?.ownerVerification ?: OwnerVerification()
    val approved = record.status == VerificationStatus.APPROVED ||
        (record.status == VerificationStatus.NONE && state.user?.role == "OWNER")
    val preview = !approved && photo != null
    val pending = !preview && record.status == VerificationStatus.PENDING
    val rejected = !preview && record.status == VerificationStatus.REJECTED
    val day = remember(record.requestedAt) { submissionDay(record.requestedAt) }
    val warning = record.rejectReason?.let { stringResource(R.string.cert_reason, it) }
        ?: stringResource(R.string.profile_verification_rejected)
    val warningStyle = MaterialTheme.typography.bodySmall
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val extraHeight = if (rejected) with(androidx.compose.ui.platform.LocalDensity.current) {
            val width = (maxWidth - 102.dp).coerceAtLeast(100.dp).roundToPx()
            val measured = measurer.measure(warning, style = warningStyle,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = width))
            val twoLines = measurer.measure("A\nA", style = warningStyle).size.height
            (measured.size.height - twoLines).coerceAtLeast(0).toDp().coerceAtMost((maxHeight - 550.dp).coerceAtLeast(0.dp))
        } else 0.dp
        val height = when {
            approved -> if (contact == null) 304 else 359
            preview -> 594
            pending -> if (record.documentUrl == null) 378 else 484
            rejected -> 430
            else -> 484
        }
        Column(Modifier.fillMaxWidth().height((height - 24).dp + extraHeight).padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(Modifier.heightIn(min = 69.dp), verticalArrangement = Arrangement.Bottom) {
                    Text(stringResource(when {
                        approved -> R.string.profile_verification_approved
                        pending -> R.string.profile_verification_pending
                        else -> R.string.cert_title
                    }), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(when {
                        approved -> stringResource(R.string.cert_badge_description)
                        preview -> stringResource(R.string.cert_check)
                        pending && day != null -> stringResource(R.string.cert_review_day, day)
                        pending -> stringResource(R.string.cert_review)
                        else -> stringResource(R.string.cert_prompt)
                    }, style = MaterialTheme.typography.labelMedium, color = CoolGray500)
                }
                Spacer(Modifier.height(16.dp))
                val document = record.documentUrl?.takeIf { Uri.parse(it).host != null }
                if (preview || pending && document != null) {
                    AsyncImage(if (preview) photo else document,
                        stringResource(if (preview) R.string.cert_photo else R.string.profile_verification_document),
                        Modifier.padding(top = 4.dp, bottom = 12.dp)
                            .then(if (preview) Modifier.fillMaxWidth().height(200.dp) else Modifier.size(90.dp))
                            .clip(RoundedCornerShape(15.dp)).background(CoolGray100),
                        contentScale = if (preview) ContentScale.Fit else ContentScale.Crop)
                }
                Column(Modifier.fillMaxWidth().background(CoolGray25, RoundedCornerShape(15.dp)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (approved) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(painterResource(R.drawable.profile_icon_badge_check_light), null, Modifier.size(24.dp), tint = androidx.compose.ui.graphics.Color.Unspecified)
                        Text(state.community?.nickname ?: state.user?.nickname ?: state.sessionNickname, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    } else {
                        if (rejected) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⚠", color = MaterialTheme.colorScheme.error)
                            Text(warning, style = warningStyle, color = MaterialTheme.colorScheme.error)
                        } else if (!preview && !pending) {
                            Text(stringResource(R.string.cert_examples), style = MaterialTheme.typography.titleSmall)
                            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(R.string.cert_license, R.string.cert_business, R.string.cert_names).forEach {
                                    Row(Modifier.heightIn(min = 21.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(Modifier.size(4.dp).background(CoolGray700, RoundedCornerShape(50)))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(it), color = CoolGray700)
                                    }
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.cert_notice), color = CoolGray500, style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.cert_private), color = CoolGray500, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
                ProfileSubmit(stringResource(when {
                    approved -> R.string.profile_confirm
                    preview -> R.string.cert_submit
                    pending -> R.string.profile_verification_reupload
                    else -> R.string.profile_verification_upload
                }), !state.busy, when { approved -> onClose; preview -> onSubmit; else -> onPick })
                if (!approved || contact != null) {
                    if (approved) Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { when {
                        approved && contact != null -> onContact(contact)
                        preview -> onPick()
                        else -> onClose()
                    } }, modifier = Modifier.fillMaxWidth().heightIn(min = 51.dp)) {
                        Text(stringResource(when {
                            approved -> R.string.cert_contact
                            preview -> R.string.cert_repick
                            else -> R.string.profile_cancel
                        }), color = CoolGray500)
                    }
                }
            }
        }
    }
}
