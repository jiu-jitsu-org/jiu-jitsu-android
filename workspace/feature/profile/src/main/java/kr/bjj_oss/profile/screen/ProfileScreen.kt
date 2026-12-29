package kr.bjj_oss.profile.screen

import kr.bjj_oss.ui.components.dialog.AlertAction
import kr.bjj_oss.ui.components.dialog.AppAlertDialog
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import kr.bjj_oss.ui.showProfileSuspensionToast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import kr.bjj_oss.ui.belt.LocalBeltFold
import kr.bjj_oss.ui.theme.ColorSemantic
import kr.bjj_oss.ui.theme.CoolGray200
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.model.*
import kr.bjj_oss.profile.R
import kr.bjj_oss.profile.components.*
import kr.bjj_oss.profile.model.*
import kr.bjj_oss.profile.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import kr.bjj_oss.ui.components.TabRootScroll

@Serializable
data class CompetitionEditorDestination(
    val originalIndex: Int = -1,
    val groupKey: String? = null,
    val webName: String? = null,
    val webYear: Int? = null,
    val webId: Int? = null,
    val divisionCompetitionId: Int? = null,
)

@Serializable
data object ProfileCommunityDestination

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    padding: PaddingValues,
    onAcademyClick: (String) -> Unit = {},
    onMyStyleClick: (String) -> Unit = {},
    onCompetitionClick: () -> Unit = {},
    onNicknameClick: (String) -> Unit = {},
    onEditCompetition: (CompetitionEditorDestination) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onCommunityClick: () -> Unit = {},
    onLoginClick: () -> Unit = {},
    onHeaderAppearanceChanged: (Boolean) -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    active: Boolean = true,
    onRootScroll: (TabRootScroll) -> Unit = {},
    onRootObscured: (Boolean) -> Unit = {},
) {
    val model = hiltViewModel<ProfileViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentlyActive by rememberUpdatedState(active)
    DisposableEffect(owner, model) {
        val observer =
            LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && currentlyActive) model.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf<Pair<CompetitionGroup, IndexedValue<CompetitionInfo>>?>(null) }
    var deleteGroup by remember { mutableStateOf<CompetitionGroup?>(null) }
    var verification by rememberSaveable { mutableStateOf(false) }
    var certPhoto by rememberSaveable(state.avatarSession) { mutableStateOf<String?>(null) }
    var method by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    var waitingForImageEditor by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closingSheet by remember { mutableStateOf(false) }
    // 탭 생성(미리 mount)과 실제 진입을 구분한다. MY 재선택은 active가 변하지 않아 재조회하지 않는다.
    LaunchedEffect(active) { if (active) model.refresh() }
    val showPromotion = active && !state.busy && state.beltPromotion != null && sheet == null && cropUri == null && deleteGroup == null
    LaunchedEffect(active, sheet, cropUri, deleteGroup, state.imageOperation, showPromotion) {
        onRootObscured(active && (showPromotion || sheet != null || cropUri != null || deleteGroup != null ||
            state.imageOperation == ImageOperation.VERIFICATION))
    }

    fun afterSheet(action: () -> Unit) {
        if (closingSheet) return
        closingSheet = true
        scope.launch {
            try {
                sheetState.hide(); sheet = null; action()
            } finally {
                closingSheet = false
            }
        }
    }

    LaunchedEffect(model) {
        launch { model.suspensionEvents.collect { context.showProfileSuspensionToast(it) } }
        model.events.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(waitingForImageEditor, state.avatarSession) {
        if (waitingForImageEditor) {
            val available = model.loadAvatarEditorProfile()
            waitingForImageEditor = false
            if (available && sheet == null && cropUri == null && deleteGroup == null &&
                model.state.value.beltPromotion == null && currentlyActive && model.state.value.imageOperation == null) sheet = if (verification) "verification" else "image"
            else if (!available && !state.isGuest) Toast.makeText(context, if (verification) R.string.cert_load_error else R.string.profile_image_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(sheet, state.sessionReady, state.community?.beltRank) {
        if (sheet == "pattern" && state.sessionReady && state.community?.beltRank == null) sheet = null
    }
    LaunchedEffect(state.sessionReady, state.isGuest) {
        if (state.sessionReady && state.isGuest) {
            sheet = null; cropUri = null; pickedUri = null; waitingForImageEditor = false
        }
    }

    // Keep the picker result across a window recreation even while the sheet is animating out.
    LaunchedEffect(pickedUri, active, state.sessionReady, state.user?.id) {
        val picked = pickedUri ?: return@LaunchedEffect
        if (!active || state.user == null || state.isGuest) return@LaunchedEffect
        if (sheet != "image" || closingSheet || state.imageOperation != null) {
            pickedUri = null
            return@LaunchedEffect
        }
        sheetState.hide()
        sheet = null
        pickedUri = null
        if (verification) { certPhoto = picked; sheet = "verification" } else cropUri = picked
    }

    fun selected(uri: Uri?) {
        if (uri != null) pickedUri = uri.toString()
    }

    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { selected(it) }

    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            selected(if (success) cameraUri?.let(Uri::parse) else null); cameraUri = null
        }

    fun cameraUnavailable() {
        afterSheet { Toast.makeText(context, R.string.avatar_no_camera, Toast.LENGTH_SHORT).show() }
    }

    fun launchCamera() {
        try {
            val folder = File(context.cacheDir, "profile_images").apply { mkdirs() }
            val file = File.createTempFile("profile_", ".jpg", folder)
            val uri =
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraUri = uri.toString(); camera.launch(uri); method = "camera"
        } catch (_: android.content.ActivityNotFoundException) {
            cameraUri = null
            cameraUnavailable()
        } catch (_: Exception) {
            Toast.makeText(context, R.string.profile_image_upload_error, Toast.LENGTH_SHORT).show()
        }
    }

    val activity = LocalActivity.current
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchCamera()
            } else {
                val showSettings = activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                afterSheet {
                    verification = false
                    cameraDenied = showSettings
                }
            }
        }

    // MY 위를 덮는 편집 시트 · 승급 축하 화면(iOS myScreen과 같은 순서). 한 항목 안에서 시트가 바뀌어도
    // (사진 시트 → 자르기, 인증 시트 → 사진 고르기) section이 같으면 한 번만 남는다.
    val overlay: Pair<String, String?>? = when {
        !active -> null
        showPromotion -> "belt_promotion" to null
        sheet == "competition" -> "my_profile_edit" to "competition"
        sheet == "pattern" -> "my_profile_edit" to "header_pattern"
        cropUri != null && !verification -> "my_profile_edit" to "photo"
        sheet == "belt" -> "my_profile_edit" to "belt"
        verification && sheet in listOf("image", "verification") -> "my_profile_edit" to "owner_cert"
        sheet == "image" -> "my_profile_edit" to "photo"
        else -> null
    }
    // 사진 · 인증 사진은 이 화면이 사진 선택기 · 카메라(다른 앱 화면)를 띄우므로 돌아와도 resume으로 남기지 않는다.
    kr.bjj_oss.ui.ScreenExposure(overlay?.first, overlay?.second,
        logResume = overlay?.second != "photo" && overlay?.second != "owner_cert") {
        model.analytics.record("screen_view", it)
    }
    if (active && cameraDenied) AppAlertDialog(
        onDismissRequest = { cameraDenied = false },
        title = { Text(stringResource(R.string.profile_camera_access_title)) },
        message = stringResource(R.string.profile_camera_access_message),
        primary = AlertAction(stringResource(R.string.profile_camera_access_settings), {
            cameraDenied = false
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName)))
        }),
        secondary = AlertAction(stringResource(R.string.profile_camera_access_close), { cameraDenied = false }),
    )
    val hasOpenedFavorites by model.hasOpenedFavorites.collectAsStateWithLifecycle()
    // 저장 중에도 버튼은 켜 두고, 누를 때 열 수 없는 이유를 알린다(iOS와 같음).
    MyProfileContent(
        state, padding, modifier, onAvatarDisplayed = model::avatarDisplayed,
        onNickname = { if (model.allowProfileEdit()) onNicknameClick(state.nickname) },
        onAcademy = { if (model.allowProfileEdit()) onAcademyClick(state.community?.academyName.orEmpty()) },
        onBelt = { if (model.allowProfileEdit()) sheet = "belt" },
        onStyle = { if (model.allowProfileEdit()) onMyStyleClick(it) },
        hasOpenedFavorites = hasOpenedFavorites,
        onFavoritesOpened = model::recordFavoritesOpened,
        onCompetition = { if (model.allowProfileEdit()) onCompetitionClick() },
        onGroup = { group, entry -> if (model.allowProfileEdit()) { selection = group to entry; sheet = "competition" } },
        onImage = {
            if (model.allowImageEdit()) {
                verification = false
                if (state.user != null) sheet = "image"
                else waitingForImageEditor = true
            }
        },
        onPickPattern = { sheet = "pattern" },
        onVerification = {
            if (!state.busy) {
                verification = true
                certPhoto = null
                if (state.user == null) waitingForImageEditor = true else sheet = "verification"
            }
        },
        onSettings = onSettingsClick,
        onCommunity = onCommunityClick,
        onLogin = onLoginClick,
        onRetry = { model.refresh(initial = true) },
        onMove = model::moveGroup,
        onCancelOrder = model::cancelOrder,
        onSaveOrder = model::saveOrder,
        onChrome = onHeaderAppearanceChanged,
        // 밀어 넣은 MY는 닫히면 저장 · 사진 작업이 결과 안내 없이 끊긴다 — 머물며 알린다.
        onBack = onBackClick?.let { back -> { if (model.state.value.busy) model.notifyBusy() else back() } },
        active = active,
        onRootScroll = onRootScroll,
    )

    // Dialog는 별도 Window라 부모의 alpha/접근성 숨김만으로 가려지지 않는다.
    // 푸시/외부 탐색으로 비활성화되면 표시만 중단하고, 복귀할 편집 상태는 유지한다.
    if (active && sheet == "pattern") {
        state.community?.beltRank?.let { rank ->
            HeaderPatternDialog(rank, state.headerPattern, true,
                onApply = { model.changeHeaderPattern(it.name) }, onDismiss = { sheet = null })
        }
    } else if (active && sheet != null) key(sheet) {
        val beltSheet = sheet == "belt"
        ModalBottomSheet(
            modifier = if (beltSheet || sheet == "verification" || sheet == "image" || sheet == "competition") beltSheetPaneModifier() else Modifier,
            onDismissRequest = { sheet = null; verification = false; certPhoto = null; method = null },
            sheetState = sheetState,
            sheetMaxWidth = 600.dp,
            containerColor = if (beltSheet || sheet == "verification" || sheet == "image") ColorSemantic.Surface.SurfaceContainer else BottomSheetDefaults.ContainerColor,
            contentWindowInsets = {
                if (beltSheet) WindowInsets.safeDrawing else BottomSheetDefaults.windowInsets
            },
            dragHandle = {
                if (beltSheet || sheet == "verification" || sheet == "competition" || sheet == "image") {
                    Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                        Spacer(Modifier.size(48.dp, 4.dp).background(CoolGray200, RoundedCornerShape(50)))
                    }
                } else BottomSheetDefaults.DragHandle()
            },
        ) {
            when (sheet) {
                "belt" -> BeltPickerSheet(
                    state.community?.beltRank,
                    state.community?.beltStripe
                ) { rank, stripe -> afterSheet { model.changeBelt(rank, stripe) } }

                "image" -> ProfileImageBottomSheet(
                    title = stringResource(if (verification) R.string.profile_image_options else R.string.profile_image_edit_title),
                    enabled = state.imageOperation == null && !closingSheet && pickedUri == null,
                    canDelete = !verification && state.avatarUrl != null,
                    onCameraClick = {
                        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) cameraUnavailable()
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                            launchCamera()
                        else permission.launch(Manifest.permission.CAMERA)
                    },
                    onGalleryClick = {
                        method = "album"
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onDeleteClick = { afterSheet { model.deleteImage() } },
                    onCancelClick = { afterSheet { verification = false } },
                )

                "verification" -> VerificationSheet(state, certPhoto,
                    onPick = { afterSheet { certPhoto = null; sheet = "image" } },
                    onSubmit = { certPhoto?.let { photo ->
                        afterSheet { certPhoto = null; model.uploadImage(photo, true, method) }
                    } },
                    onClose = { afterSheet { certPhoto = null } },
                    onContact = { address -> afterSheet {
                        val result = openVerificationMail(context, address)
                        model.analytics.record("support_contact", mapOf("from" to "owner_cert", "result" to result))
                    } },
                )

                "competition" -> selection?.let { (group, entry) ->
                    val groups = state.community?.competitions.orEmpty().competitionGroups()
                    val reorder = !state.saving && groups.groupBy { it.pinned }.values.any { it.size > 1 }
                    Column(Modifier.fillMaxWidth().height(if (reorder) 474.dp else 415.dp)
                        .padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                        Text(competitionTitle(group), Modifier.padding(vertical = 12.dp), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge)
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
                            .padding(top = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompetitionOption(divisionLabel(entry.value, group.entries.map { it.value.belt }.distinct().size > 1), !state.saving, {
                                afterSheet {
                                    val latest = model.state.value.community?.competitions.orEmpty()
                                    val index = if (latest.getOrNull(entry.index) == entry.value) entry.index else latest.indexOf(entry.value)
                                    if (index >= 0) onEditCompetition(CompetitionEditorDestination(originalIndex = index))
                                }
                            }, chevron = true) { MedalIcon(entry.value.competitionRank, Modifier.size(18.dp)) }
                            CompetitionOption(stringResource(if (group.pinned) R.string.profile_unpin else R.string.profile_pin),
                                !state.saving, { afterSheet { model.togglePin(group) } }) { OptionIcon(R.drawable.record_pin) }
                            CompetitionOption(stringResource(R.string.profile_division_add), !state.saving,
                                { afterSheet { onEditCompetition(CompetitionEditorDestination(
                                    groupKey = group.key, divisionCompetitionId = entry.value.competitionId,
                                )) } }, chevron = true) { OptionIcon(R.drawable.profile_icon_plus) }
                            if (reorder) CompetitionOption(stringResource(R.string.profile_order), true,
                                { afterSheet { model.beginOrder() } })
                            CompetitionOption(stringResource(R.string.profile_delete), !state.saving,
                                { afterSheet { deleteGroup = group } }) { OptionIcon(R.drawable.record_trash) }
                        }
                        Spacer(Modifier.height(8.dp))
                        CompetitionOption(stringResource(R.string.profile_cancel), true, { afterSheet {} })
                    }
                }
            }
        }
    }

    state.beltPromotion?.let { promotion ->
        key(promotion) {
            BeltPromotionScreen(promotion, state.user?.profileImageUrl, showPromotion, model::dismissBeltPromotion)
        }
    }

    LaunchedEffect(sheet, selection) { if (sheet == "competition" && selection == null) sheet = null }

    val pending = deleteGroup

    if (active && pending != null) AppAlertDialog(
        onDismissRequest = { deleteGroup = null },
        title = { Text(stringResource(R.string.profile_competition_delete_title)) },
        // 부문 하나면 '…의 부문 1개가 함께'가 어색하다 — 그 기록이 지워진다고만 쓴다(iOS).
        message = if (pending.entries.size == 1) stringResource(R.string.record_delete_body, competitionTitle(pending))
            else stringResource(R.string.profile_competition_delete_body, competitionTitle(pending), pending.entries.size),
        destructive = true,
        primary = AlertAction(stringResource(R.string.profile_delete), {
            model.deleteGroup(pending); deleteGroup = null
        }),
        secondary = AlertAction(stringResource(R.string.profile_cancel), { deleteGroup = null }),
    )
    if (active) cropUri?.let { uri ->
        ProfileCropDialog(uri, onCancel = { cropUri = null }, onCropped = { output ->
            cropUri = null; model.uploadImage(output, false, method)
        })
    }
    BackHandler(enabled = active && (state.imageOperation == ImageOperation.VERIFICATION || (onBackClick != null && state.busy))) {
        if (onBackClick != null) model.notifyBusy()
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = state.imageOperation == ImageOperation.VERIFICATION,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)),
    ) { Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable {}, contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(56.dp), color = Color.White)
    } }
}

@Composable
private fun CompetitionOption(label: String, enabled: Boolean, onClick: () -> Unit, chevron: Boolean = false, icon: (@Composable () -> Unit)? = null) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().heightIn(min = 51.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            icon?.invoke()
            Text(label, Modifier.weight(1f))
            if (chevron) Text("›")
        }
    }
}

@Composable
private fun OptionIcon(resource: Int) {
    Icon(androidx.compose.ui.res.painterResource(resource), null, Modifier.size(18.dp))
}

private fun competitionTitle(group: CompetitionGroup): String =
    competitionTitle(group.first.competitionName.orEmpty(), group.first.competitionYear)

// Padding outside the sheet constrains both its surface and drag anchors in the dialog window.
@Composable
internal fun beltSheetPaneModifier(): Modifier {
    val fold = LocalBeltFold.current ?: return Modifier
    val size = LocalWindowInfo.current.containerSize
    val bounds = fold.boundsInWindow
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return with(LocalDensity.current) {
        if (fold.horizontal && bounds.top > 0 && bounds.bottom < size.height) {
            val lower = size.height - bounds.bottom
            if (lower >= bounds.top) Modifier.padding(top = bounds.bottom.toDp())
            else Modifier.padding(bottom = (size.height - bounds.top).toDp())
        } else if (!fold.horizontal && bounds.left > 0 && bounds.right < size.width) {
            val right = size.width - bounds.right
            val useLeft = bounds.left > right || (bounds.left == right && ltr)
            if (useLeft) Modifier.absolutePadding(right = (size.width - bounds.left).toDp())
            else Modifier.absolutePadding(left = bounds.right.toDp())
        } else Modifier
    }
}
