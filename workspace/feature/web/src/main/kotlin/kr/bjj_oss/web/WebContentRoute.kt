package kr.bjj_oss.web

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import kr.bjj_oss.ui.components.TabRootScroll
import androidx.hilt.navigation.compose.hiltViewModel
import kr.bjj_oss.webview.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

val LocalContentCreated = staticCompositionLocalOf<(ContentCreatedKind, () -> Boolean) -> Unit> { { _, _ -> } }
val LocalWebNotificationPermission = staticCompositionLocalOf<(String, (Boolean) -> Unit) -> Unit> { { _, reply -> reply(false) } }

/** Reusable container for the trusted frontend. App supplies its native login/signup composition. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebContentRoute(
    padding: PaddingValues,
    onFullscreenChanged: (Boolean) -> Unit,
    loginContent: @Composable (onFinished: (Boolean) -> Unit) -> Unit,
    onOpenCompetition: (WebMessage.OpenCompetitionRecord) -> Unit,
    onOpenProfile: (WebMessage.OpenUserProfile) -> Unit,
    modifier: Modifier = Modifier,
    initialPath: String = "/",
    model: WebViewModel = hiltViewModel(),
    // 기존 호출부 호환용. 서브뷰에는 네이티브 상단 바를 표시하지 않는다.
    subviewActions: (url: String) -> WebSubviewActions = { WebSubviewActions() },
    onCloseInitialSubview: (() -> Unit)? = null,
    // 요청 ID와 경로가 함께 있어 같은 콘텐츠를 나중에 다시 누른 이벤트도 구별할 수 있다.
    pushRequest: String? = null,
    onPushConsumed: (String) -> Unit = {},
    // 유지된 비활성 탭은 WebView/DOM만 보존하고 입력·Back·모달 표시를 받지 않는다.
    active: Boolean = true,
    screenObscured: Boolean = false,
    selectedTab: Boolean? = null,
    dockReservedHeight: Dp = 0.dp,
    scrollToTopToken: Long = 0,
    refreshHeaderToken: Long = 0,
    onRootScroll: (TabRootScroll) -> Unit = {},
    onRootSheetOpen: (Boolean) -> Unit = {},
    onRootLoadFinished: () -> Unit = {},
    // 커뮤니티는 피드 루트 위에 상세를 열고, 독립 탭은 initialPath 자체를 루트로 사용한다.
    useCommunityRoot: Boolean = true,
    pullToRefreshEnabled: Boolean = false,
    headerTint: Color? = null,
    onRootTint: (Color?) -> Unit = {},
    homeFeedRequest: String? = null,
    onHomeFeedConsumed: () -> Unit = {},
    onOpenHomeFeed: (String) -> Unit = {},

) {
    val context = LocalContext.current
    val loggedIn by model.loggedIn.collectAsState(initial = false)
    val hasUnread by model.hasUnread.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, model, useCommunityRoot) {
        // SDK가 백그라운드 알림을 직접 표시하면 Service 수신 신호가 없으므로 복귀 때 재조회한다.
        val observer = LifecycleEventObserver { _, event ->
            if (useCommunityRoot && event == Lifecycle.Event.ON_RESUME) model.unreadNoticeCnt()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val scope = rememberCoroutineScope()
    val policy = remember(model.origin) {
        runCatching {
            WebUrlPolicy(
                model.origin,
                model.debuggingEnabled
            )
        }.getOrNull()
    }
    if (policy == null) {
        LaunchedEffect(Unit) { onRootLoadFinished() }
        WebFailure(
            stringResource(R.string.web_configuration_missing),
            {},
            modifier.padding(padding)
        )
        return
    }
    var controller by remember { mutableStateOf<WebHostController?>(null) }
    val notificationPermission by rememberUpdatedState(LocalWebNotificationPermission.current)
    val contentCreated by rememberUpdatedState(LocalContentCreated.current)
    var launchedFile by remember { mutableStateOf<FileRequest?>(null) }
    val fileLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val request = launchedFile
            launchedFile = null
            if (request != null) scope.launch {
                val uris = withContext(Dispatchers.IO) {
                    if (result.resultCode != android.app.Activity.RESULT_OK) null else runCatching {
                        val data = result.data
                        val candidates = data?.clipData?.let { clip ->
                            (0 until clip.itemCount).map {
                                clip.getItemAt(it).uri
                            }
                        }
                            ?: listOfNotNull(data?.data)
                        candidates.distinct().take(request.limit).filter { uri ->
                            uri.scheme == "content" &&
                                    context.packageManager.resolveContentProvider(
                                        uri.authority.orEmpty(),
                                        0
                                    )?.packageName != context.packageName &&
                                    uri.authority != "${context.packageName}.fileprovider" &&
                                    context.contentResolver.getType(uri)
                                        ?.startsWith("image/") == true &&
                                    context.contentResolver.openAssetFileDescriptor(uri, "r")
                                        ?.use { true } == true
                        }.takeIf { it.isNotEmpty() }?.toTypedArray()
                    }.getOrNull()
                }
                controller?.finishFile(uris, request)
            }
        }
    val initialUrl = remember(policy, initialPath) {
        (policy.origin + initialPath).also {
            require(
                initialPath.startsWith("/") && policy.isTrustedDocument(
                    it
                )
            )
        }
    }
    val openCompetition by rememberUpdatedState(onOpenCompetition)
    val openHome by rememberUpdatedState(onOpenHomeFeed)
    val openProfile by rememberUpdatedState(onOpenProfile)
    val keyboard = LocalSoftwareKeyboardController.current
    val rootUrl = if (useCommunityRoot) "${policy.origin}/" else initialUrl
    val competitionRoot = !useCommunityRoot && Uri.parse(initialUrl).path?.trimEnd('/') == "/competition"
    val host = remember(policy, model, rootUrl, initialUrl) {
        WebHostController(
            context, policy, rootUrl, initialUrl, model, scope,
            external = { url ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.web_external_unavailable, Toast.LENGTH_SHORT)
                        .show()
                }
            },
            share = { url, title ->
                try {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(
                        Intent.EXTRA_TEXT,
                        url
                    ); putExtra(Intent.EXTRA_SUBJECT, title)
                    }, context.getString(R.string.web_share)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.web_external_unavailable, Toast.LENGTH_SHORT)
                        .show()
                }
            },
            openHome = { openHome(it) },
            openCompetition = { openCompetition(it) },
            openProfile = { request -> openProfile(request) },
            closeInitialSubview = onCloseInitialSubview,
            notificationPermission = { trigger, reply -> notificationPermission(trigger, reply) },
            contentCreated = { kind, eligible -> contentCreated(kind, eligible) },
            chooseFile = { request ->
                if (launchedFile != null) controller?.finishFile(null, request)
                else {
                    launchedFile = request
                    try {
                        fileLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, request.multiple)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    } catch (_: ActivityNotFoundException) {
                        launchedFile = null; controller?.finishFile(null, request)
                    }
                }
            },
        )
    }
    val collectionEnabled by model.analyticsEnabled.collectAsState()
    LaunchedEffect(host, collectionEnabled) {
        if (!collectionEnabled) host.clearAnalytics()
    }
    val topPage = host.top
    val screen = topPage?.let { host.screens[it] }
    val visible = collectionEnabled && active && !screenObscured && pushRequest == null && !host.loginVisible && host.surface == null && host.fileRequest == null
    var previousSelection by remember(host) { mutableStateOf(selectedTab) }
    var enteredFromTab by remember(host) { mutableStateOf(false) }
    SideEffect {
        if (previousSelection != selectedTab) {
            enteredFromTab = selectedTab == true
            previousSelection = selectedTab
        }
    }
    LaunchedEffect(host, topPage, screen, visible, lifecycleOwner) {
        if (visible && screen != null) {
            var resumed = false
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                kotlinx.coroutines.delay(500)
                val source = when {
                    resumed -> "resume"
                    host.consumeBack(topPage) -> "back"
                    enteredFromTab -> "tab_bar"
                    else -> screen.parameters["from"]
                }
                val params = screen.parameters.toMutableMap()
                params["screen_class"] = "webview"
                source?.let { params["from"] = it }
                model.recordWebEvent(screen.name, params, screen.integers)
                enteredFromTab = false
                resumed = true
            }
        }
    }
    SideEffect { controller = host; host.active = active }
    val consumePush by rememberUpdatedState(onPushConsumed)
    val pushPath = pushRequest?.substringAfter('|', "")
    val pushReady = active && !host.preparing && !host.preparationFailed && !host.loginVisible &&
            host.surface == null && host.fileRequest == null && host.top?.backGuard != true
    LaunchedEffect(host, pushRequest, pushReady, host.entries.size) {
        // 성공적으로 웹 스택에 반영한 이후에만 Activity의 pending 입력을 제거한다.
        if (pushRequest != null && pushPath != null && pushReady && host.openPushDetail(pushPath)) {
            consumePush(pushRequest)
        }
    }
    val fullscreen = host.entries.size > 1 || host.loginVisible
    val updateFullscreen by rememberUpdatedState(onFullscreenChanged)
    LaunchedEffect(fullscreen, active) { updateFullscreen(active && fullscreen) }
    DisposableEffect(host) { onDispose { host.destroy(); updateFullscreen(false) } }
    LaunchedEffect(host) {
        var first = true
        model.revisions.collect {
            if (first) {
                first = false; host.prepare()
            } else host.sessionChanged(model.token())
        }
    }
    LaunchedEffect(host.entries.size) {
        // 알림함/상세에서 돌아오면 웹·서버가 반영한 읽음 상태를 다시 조회한다.
        if (useCommunityRoot) model.unreadNoticeCnt()
    }
    LaunchedEffect(host) { model.tokenRotations.collect(host::tokenRotated) }
    LaunchedEffect(host) { model.profileEvents.collect(host::profileChanged) }
    val imeVisible = WindowInsets.isImeVisible
    val density = LocalDensity.current
    val rootPage = host.entries.firstOrNull()?.page
    LaunchedEffect(homeFeedRequest, active, host.preparing, rootPage) {
        if (active && homeFeedRequest != null && !host.preparing && rootPage != null) {
            host.showHomeFeed(homeFeedRequest)
            onHomeFeedConsumed()
        }
    }
    val tint = rootPage?.headerTint?.let { Color(it) }
    LaunchedEffect(tint, active, fullscreen) { if (active) onRootTint(tint.takeUnless { fullscreen }) }
    val rootSheet = rootPage?.sheetOpen == true
    val deviceBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reportScroll by rememberUpdatedState(onRootScroll)
    val reportSheet by rememberUpdatedState(onRootSheetOpen)
    val reportLoaded by rememberUpdatedState(onRootLoadFinished)
    LaunchedEffect(
        active,
        refreshHeaderToken
    ) { if (useCommunityRoot && (active || refreshHeaderToken > 0)) model.unreadNoticeCnt() }
    LaunchedEffect(host.preparing, host.preparationFailed, rootPage?.loading) {
        if (!host.preparing && (host.preparationFailed || rootPage?.loading == false)) reportLoaded()
    }
    LaunchedEffect(rootSheet, active) { reportSheet(active && rootSheet) }
    DisposableEffect(rootPage, active, density) {
        if (active) rootPage?.reportRootScroll { offset, max, user ->
            reportScroll(TabRootScroll(offset / density.density, max / density.density, user))
        }
        onDispose { rootPage?.reportRootScroll(null) }
    }
    LaunchedEffect(rootPage, active, fullscreen, scrollToTopToken) {
        if (active && !fullscreen && !rootSheet) rootPage?.scrollToTop(scrollToTopToken)
    }
    // 도크가 스크롤로 숨겨져도 예약 공간은 고정. 웹 시트/IME만 예외로 0을 전달한다.
    // 본문 viewport는 도크 뒤까지 유지하고 마지막 콘텐츠만 DOM 끝 여백으로 보호한다.
    LaunchedEffect(rootPage, dockReservedHeight, imeVisible, rootSheet, deviceBottom, density) {
        rootPage?.setBottomContentInset(with(density) {
            if (imeVisible || rootSheet) 0 else dockReservedHeight.roundToPx()
        })
        rootPage?.setDeviceBottomInset(with(density) {
            if (imeVisible || dockReservedHeight == 0.dp) 0 else deviceBottom.roundToPx()
        })
    }
    // 상단 버튼과 시스템 Back을 같은 경로로 연결한다. 표면/로그인을 먼저 닫고,
    // 일반 웹 입력 중에는 IME만 숨긴 뒤 다음 Back에서 guard/히스토리/pop을 판단한다.
    val onBack: () -> Unit = {
        if (host.surface != null || host.loginVisible) host.back()
        else if (imeVisible) keyboard?.hide()
        else host.back()
    }
    BackHandler(enabled = active && (host.canHandleBack() || imeVisible), onBack = onBack)

    val fullHeightHome = useCommunityRoot && initialPath == "/"
    val topInset = padding.calculateTopPadding()
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val containerPadding = if (fullHeightHome) PaddingValues(
        start = padding.calculateStartPadding(layoutDirection),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = padding.calculateBottomPadding(),
    ) else padding
    Box(modifier) {
        Surface(Modifier
            .fillMaxSize()
            .padding(containerPadding)
            .consumeWindowInsets(padding)
            .imePadding()) {
            Box(Modifier.fillMaxSize()) {
                host.entries.forEachIndexed { index, entry ->
                    key(entry.page.document.id) {
                        val visible =
                            active && index == host.entries.lastIndex && !host.loginVisible
                        // 모든 entry를 composition에 유지해야 AndroidView가 재생성되지 않는다.
                        // 부모는 그리기/접근성에서 제외하고 실제 WebView는 GONE/onPause 처리한다.
                        // 루트의 헤더 공간은 entry에 귀속시켜 자식 진입 시 제거하지 않는다.
                        // 표시 상태가 바뀌어도 modifier 노드를 추가/제거하지 않는다.
                        // WebPageView의 composition도 고정해 부모/비활성 탭의 런타임을 보존한다.
                        val visibilityModifier = Modifier
                            .graphicsLayer { alpha = if (visible) 1f else 0f }
                            .semantics { if (!visible) hideFromAccessibility() }
                        var headerHeight by remember { mutableIntStateOf(0) }
                        val glass = entry.page.topGlass
                        LaunchedEffect(glass, headerHeight) { entry.page.setHeaderObscured(if (glass) headerHeight else 0) }
                        Box(Modifier
                            .fillMaxSize()
                            .then(visibilityModifier)) {
                            if (index == 0 && useCommunityRoot) {
                                // 사용자에게는 entries.size == 1 && !loginVisible일 때만 보인다.
                                // 숨겨진 부모도 같은 composition/레이아웃 구조를 유지한다.
                                WebRootTopBar(
                                    modifier = Modifier.zIndex(1f).onSizeChanged { headerHeight = it.height },
                                    statusBarHeight = if (fullHeightHome) topInset else 0.dp,
                                    tint = tint ?: headerTint,
                                    glass = glass,
                                    dimmed = entry.page.sheetDimmed,
                                    enabled = visible && !host.preparing && !host.preparationFailed &&
                                        host.surface == null && host.fileRequest == null,
                                    loggedIn = loggedIn,
                                    hasUnread = hasUnread,
                                    onNotifications = { host.openNativeSubview("/community/notifications") },
                                    onSearch = { host.openNativeSubview("/community/search") },
                                )
                            }
                            // 바깥 Column은 스크롤하지 않는다. 서브뷰에는 헤더가 없으므로
                            // 이 본문이 상단 바 영역까지 포함한 남은 전체 높이를 사용한다.
                            Box(Modifier
                                .fillMaxSize()
                                .padding(top = with(density) { if (fullHeightHome && index > 0) topInset else (if (glass) 0 else headerHeight).toDp() })) {
                                RefreshableWebPage(
                                    page = entry.page, visible = visible, enabled = pullToRefreshEnabled,
                                    inputAllowed = !imeVisible && !host.preparing && host.surface == null &&
                                        host.fileRequest == null && !entry.page.backGuard && !entry.page.sheetOpen,
                                    detail = index > 0 || (!useCommunityRoot && !competitionRoot),
                                    competition = index == 0 && competitionRoot,
                                    headerOverlapPx = if (glass) headerHeight else 0,
                                    headerTint = entry.page.headerTint?.let { Color(it) } ?: headerTint,
                                ) { bandVisible ->
                                    if (visible && entry.page.loading && !entry.page.loadingFromPull && !bandVisible) WebLoading()
                                    if (visible && entry.page.failed && !bandVisible) {
                                        WebFailure(stringResource(R.string.web_load_failed), { host.retry(entry.page) })
                                    }
                                }
                            }
                        }
                    }
                }
                if (host.preparing) WebLoading()
                if (host.preparationFailed) WebFailure(
                    stringResource(R.string.web_load_failed),
                    host::prepare
                )
            }
        }
        if (active && host.loginVisible) Surface(Modifier.fillMaxSize()) { loginContent(host::completeLogin) }
    }
    if (active) WebNativeSurfaces(host)
}

@Composable
private fun WebLoading() {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator()
            Text(stringResource(R.string.web_loading), Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun WebFailure(message: String, retry: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(message)
            Button(onClick = retry, modifier = Modifier.padding(top = 16.dp)) {
                Text(
                    stringResource(
                        R.string.web_retry
                    )
                )
            }
        }
    }
}
