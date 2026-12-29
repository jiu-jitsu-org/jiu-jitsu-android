package kr.bjj_oss.profile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kr.bjj_oss.profile.R
import kr.bjj_oss.ui.R as UiR
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.ColorSemantic

@Composable
internal fun ProfileImageBottomSheet(
    title: String,
    enabled: Boolean,
    canDelete: Boolean,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ColorComponents.SectionHeader.Title)
        }
        Spacer(Modifier.height(36.dp))
        ProfileSheetActionRow(stringResource(R.string.profile_image_take_photo), enabled, onCameraClick, chevron = true)
        Spacer(Modifier.height(8.dp))
        ProfileSheetActionRow(stringResource(R.string.profile_image_find_album), enabled, onGalleryClick, chevron = true)
        if (canDelete) {
            Spacer(Modifier.height(8.dp))
            ProfileSheetActionRow(stringResource(R.string.profile_delete), enabled, onDeleteClick)
        }
        Spacer(Modifier.height(28.dp))
        val interaction = remember { MutableInteractionSource() }
        val neutral = ColorComponents.Button.Neutral
        Box(
            Modifier.fillMaxWidth().heightIn(min = 51.dp).clip(RoundedCornerShape(12.dp))
                .background(if (interaction.collectIsPressedAsState().value) neutral.PressedBg else neutral.DefaultBg)
                .clickable(interaction, indication = null, role = Role.Button, onClick = onCancelClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.profile_cancel), style = MaterialTheme.typography.headlineMedium,
                color = neutral.DefaultText)
        }
    }
}

@Composable
internal fun ProfileSheetActionRow(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    chevron: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    // 사진과 대회 기록 모두 기본 행은 흰 시트 바탕을 그대로 보여 준다.
    // 같은 interaction을 클릭과 배경에 연결해 손을 떼거나 스크롤로 터치가 취소되면 강조를 해제한다.
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 51.dp).clip(RoundedCornerShape(10.dp))
            .background(if (interaction.collectIsPressedAsState().value) ColorSemantic.Surface.SurfaceSecondary else Color.Transparent)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.size(8.dp))
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = ColorComponents.BottomSheet.UnSelected.ListItem.Label)
        if (chevron) Icon(painterResource(UiR.drawable.ic_arow_right), null, Modifier.size(24.dp),
            tint = ColorComponents.BottomSheet.Selected.ListItem.FollowingIcon)
    }
}
