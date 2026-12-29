package kr.bjj_oss.web

import android.net.ConnectivityManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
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
import kr.bjj_oss.ui.components.button.NeutralButton
import kr.bjj_oss.ui.components.TabRootScroll
import androidx.hilt.navigation.compose.hiltViewModel
import kr.bjj_oss.webview.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

private val postDetailPath = Regex("/community/[0-9]+/?")

/** 앱 루트가 만료 알럿을 표시하는 동안 각 웹 화면의 로그인 요청을 취소하기 위한 값. */
val LocalSuppressWebLoginPrompt = staticCompositionLocalOf { false }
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
    // fromScreen: 프로필을 연 웹 화면 이름(그 페이지가 알린 screen_name). profile_view from에 쓴다.
    onOpenProfile: (request: WebMessage.OpenUserProfile, fromScreen: String?) -> Unit,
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
    onPostBehindSystemBars: (Boolean) -> Unit = {},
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
    val openExternalUrl = rememberExternalUrlLauncher()
    val loggedIn by model.loggedIn.collectAsState(initial = false)
    val hasUnread by model.hasUnread.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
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
    fun finishPhotoSelection(candidates: List<Uri>) {
        val request = launchedFile ?: return
        launchedFile = null
        scope.launch {
            val uris = withContext(Dispatchers.IO) {
                runCatching {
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
    val singlePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        finishPhotoSelection(listOfNotNull(it))
    }
    val multiplePhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) {
        finishPhotoSelection(it)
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
    val hasRootHeader = useCommunityRoot || competitionRoot
    val host = remember(policy, model, rootUrl, initialUrl) {
        WebHostController(
            context, policy, rootUrl, initialUrl, model, scope,
            // 커뮤니티·대회는 새 창을 쓰지 않아 target="_blank"도 일반 탐색을 거쳐 이 콜백에 도달한다.
            external = openExternalUrl,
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
            openProfile = { request, fromScreen -> openProfile(request, fromScreen) },
            closeInitialSubview = onCloseInitialSubview,
            closeStackOnHomeFeed = competitionRoot,
            notificationPermission = { trigger, reply -> notificationPermission(trigger, reply) },
            contentCreated = { kind, eligible -> contentCreated(kind, eligible) },
            chooseFile = { request ->
                if (launchedFile != null) controller?.finishFile(null, request)
                else {
                    launchedFile = request
                    try {
                        val images = ActivityResultContracts.PickVisualMedia.ImageOnly
                        if (request.multiple) {
                            multiplePhotos.launch(PickVisualMediaRequest(mediaType = images, maxItems = request.limit))
                        } else {
                            singlePhoto.launch(PickVisualMediaRequest(images))
                        }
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
    val retryEntry = host.entries.lastOrNull()
    val retryPreparation = host.preparationFailure == WebLoadFailure.Connection && !host.preparationAutoRetried
    val retryDocument = !host.preparing && !host.preparationFailed &&
        retryEntry?.page?.failure == WebLoadFailure.Connection && !retryEntry.autoRetried
    if (active && !screenObscured && !host.loginVisible && (retryPreparation || retryDocument)) {
        LaunchedEffect(host, retryEntry, retryPreparation, lifecycleOwner) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val network = context.getSystemService(ConnectivityManager::class.java) ?: return@repeatOnLifecycle
                network.awaitStableConnection()
                if (retryPreparation && host.preparationFailure == WebLoadFailure.Connection && !host.preparationAutoRetried) {
                    host.prepare(automatic = true)
                } else if (retryDocument && retryEntry != null && host.top === retryEntry.page &&
                    retryEntry.page.failure == WebLoadFailure.Connection && !retryEntry.autoRetried) {
                    host.retry(retryEntry.page, automatic = true)
                }
            }
        }
    }
    val screen = topPage?.let { host.screens[it] }
    val visible = active && !screenObscured && pushRequest == null && !host.loginVisible && host.surface == null && host.fileRequest == null
    // 공유 렌더러가 죽으면 가려진 루트에도 콜백이 온다. 스택을 되돌리거나 탭으로
    // 복귀할 때까지 실패 상태를 보존하고, 실제로 보이는 RESUMED 루트만 교체한다.
    val recoveryEntry = host.entries.firstOrNull()?.takeIf {
        (useCommunityRoot || competitionRoot) && it.page.failure is WebLoadFailure.RendererGone &&
            (!it.recoveringRenderer || it.page.hasCompletedLoad)
    }
    if (visible && recoveryEntry != null && host.top === recoveryEntry.page) {
        LaunchedEffect(host, recoveryEntry, lifecycleOwner) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (host.top === recoveryEntry.page) host.retry(recoveryEntry.page, recoveringRenderer = true)
            }
        }
    }
    var previousSelection by remember(host) { mutableStateOf(selectedTab) }
    var enteredFromTab by remember(host) { mutableStateOf(false) }
    SideEffect {
        if (previousSelection != selectedTab) {
            enteredFromTab = selectedTab == true
            previousSelection = selectedTab
        }
    }
    // 화면 기록은 iOS와 같은 기준으로 남긴다(맨 위 문서 + 웹이 알린 화면이 바뀔 때만).
    // - 확인 · 선택 시트, 로그인 안내, 사진 선택처럼 잠깐 가렸다 닫히는 것은 다시 남기지 않는다
    // - 위에 뜬 화면(네이티브 화면 · 로그인 모달 · 다른 탭)이 닫혀 다시 보이면 back, 탭을 바꿔 돌아오면 tab_bar
    // - resume은 화면이 보이는 동안 앱이 멈췄다(ON_STOP) 돌아왔을 때만
    val loggedScreen = remember(host) { arrayOfNulls<Pair<WebViewPage, WebMessage.Analytics>>(1) }
    val shownScreens = remember(host) { mutableMapOf<WebViewPage, WebMessage.Analytics>() }
    var coveredAbove by remember(host) { mutableStateOf(false) }
    SideEffect { if (!active || host.loginVisible) coveredAbove = true }
    val stops = kr.bjj_oss.ui.rememberStopCount(lifecycleOwner.lifecycle)
    LaunchedEffect(host, collectionEnabled) {
        if (!collectionEnabled) { loggedScreen[0] = null; shownScreens.clear() }
    }
    LaunchedEffect(host, host.entries.map { it.page }) {
        // 닫히거나 다시 시도로 바뀐 문서는 다시 보일 일이 없다. 지운 WebView를 붙잡지 않게 기억에서 뺀다.
        val alive = host.entries.mapTo(HashSet()) { it.page }
        shownScreens.keys.retainAll(alive)
        if (loggedScreen[0]?.first !in alive) loggedScreen[0] = null
    }
    LaunchedEffect(host, topPage, screen, visible, collectionEnabled, lifecycleOwner) {
        if (collectionEnabled && visible && screen != null) {
            var loggedAt: Int? = null
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                kotlinx.coroutines.delay(500)
                val returnedFromBack = host.consumeBack(topPage)
                val source = if (loggedAt != null) {
                    // 권한 창 · 공유 시트 등으로 잠깐 멈춤(ON_PAUSE)만 있었으면 같은 화면이다.
                    if (stops.intValue == loggedAt) return@repeatOnLifecycle
                    "resume"
                } else {
                    val current = topPage to screen
                    if (loggedScreen[0] == current && !coveredAbove && !returnedFromBack) {
                        loggedAt = stops.intValue
                        return@repeatOnLifecycle
                    }
                    when {
                        shownScreens[topPage] != screen -> screen.parameters["from"]
                        enteredFromTab -> "tab_bar"
                        else -> "back"
                    }
                }
                val params = screen.parameters.toMutableMap()
                params["screen_class"] = "webview"
                if (source != null) params["from"] = source else params.remove("from")
                model.recordWebEvent(screen.name, params, screen.integers)
                loggedScreen[0] = topPage to screen
                shownScreens[topPage] = screen
                enteredFromTab = false
                coveredAbove = false
                loggedAt = stops.intValue
            }
        }
    }
    val suppressLoginPrompt = LocalSuppressWebLoginPrompt.current
    SideEffect {
        controller = host
        host.active = active
        host.suppressLoginPrompt = suppressLoginPrompt
        // 이미 웹 로그인 안내가 열려 있으면 dismissSurface가 대기 중인 요청에도 취소를 회신한다.
        // 그래야 앱 알럿을 닫은 뒤 웹 안내가 다시 나타나거나 웹 호출이 응답을 계속 기다리지 않는다.
        if (suppressLoginPrompt && host.surface is WebSurface.Login) host.dismissSurface()
    }
    val consumePush by rememberUpdatedState(onPushConsumed)
    val pushPath = pushRequest?.substringAfter('|', "")
    val imeVisible = WindowInsets.isImeVisible
    val pushReady = active && !host.preparing && !host.preparationFailed && !host.loginVisible &&
            host.surface == null && host.fileRequest == null
    LaunchedEffect(host, pushRequest, pushReady, host.entries.size, host.top?.backGuard, imeVisible) {
        // 같은 글에서 입력·로딩 중인 경우도 처리 완료다. 보류하면 나중에 문서를 교체해 초안을 잃을 수 있다.
        if (pushRequest != null && pushPath != null && pushReady && host.openPushDetail(pushPath, imeVisible)) {
            consumePush(pushRequest)
        }
    }
    val fullscreen = host.entries.size > 1 || host.loginVisible
    // 알림의 commentId 같은 쿼리와 무관하게 현재 표시할 글을 판별한다.
    val postPage = host.top?.takeIf {
        !host.loginVisible && postDetailPath.matches(Uri.parse(it.currentUrl).path.orEmpty())
    }
    val reportPost by rememberUpdatedState(onPostBehindSystemBars)
    LaunchedEffect(postPage, active) { reportPost(active && postPage != null) }
    DisposableEffect(Unit) { onDispose { reportPost(false) } }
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
    LaunchedEffect(host) { model.tokenRotations.collect(host::tokenRotated) }
    LaunchedEffect(host) { model.profileEvents.collect(host::profileChanged) }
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
    // 유지된 두 탭은 같은 저장소의 미읽음 값을 관찰한다. 실제 머리줄이 드러날 때만
    // 조회해 탭 전환, 알림함 pop, 앱 복귀가 모두 같은 읽음 상태를 반영하도록 한다.
    if (hasRootHeader && active && !fullscreen && rootPage != null && loggedIn) {
        LaunchedEffect(model, lifecycleOwner, refreshHeaderToken) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.unreadNoticeCnt()
            }
        }
    }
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
    // 일반 웹 입력 중에는 IME만 숨긴 뒤 다음 Back에서 루트 시트나 서브뷰 guard를 확인한 뒤 히스토리 이동 또는 pop을 판단한다.
    val onBack: () -> Unit = {
        if (host.surface != null || host.loginVisible) host.back()
        else if (imeVisible) keyboard?.hide()
        else host.back()
    }
    BackHandler(enabled = active && (host.canHandleBack() || imeVisible), onBack = onBack)

    // 루트 머리줄이 상태 바까지 직접 그린다. 상세는 같은 inset을 본문 위에 한 번만 둔다.
    val fullHeightRoot = competitionRoot || (useCommunityRoot && initialPath == "/")
    val topInset = padding.calculateTopPadding()
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val containerPadding = if (fullHeightRoot || postPage != null) PaddingValues(
        start = padding.calculateStartPadding(layoutDirection),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = if (postPage != null) 0.dp else padding.calculateBottomPadding(),
    ) else padding
    Box(modifier) {
        Surface(Modifier
            .fillMaxSize()
            .padding(containerPadding)
            .consumeWindowInsets(if (postPage != null) containerPadding else padding)
            .imePadding()) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                val front = host.entries.lastOrNull()
                val moving by remember(front) {
                    derivedStateOf { front != null && (front.closing || front.slide.value > 0f) }
                }
                host.entries.forEachIndexed { index, entry ->
                    key(entry.page.document.id) {
                        // 상세 사진은 웹 안의 fixed 오버레이다. viewport를 위아래로 자르면
                        // 웹에서 아무리 어둡게 그려도 바깥의 흰 띠에는 닿지 않는다.
                        // IME가 열리면 imePadding이 입력창을 올리므로 하단 보호 여백은 0으로 준다.
                        val isPost = entry.page === postPage
                        if (isPost) DisposableEffect(entry.page) {
                            // 같은 WebView가 상세에서 다른 경로로 이동하면 기존 CSS 여백을 지운다.
                            onDispose { entry.page.setPostSafeArea(0, 0) }
                        }
                        if (isPost) SideEffect {
                            entry.page.setPostSafeArea(with(density) { topInset.roundToPx() },
                                with(density) { if (imeVisible) 0 else padding.calculateBottomPadding().roundToPx() })
                        }
                        val visible =
                            active && index == host.entries.lastIndex && !host.loginVisible
                        val closing = entry.closing
                        LaunchedEffect(entry, closing, active) {
                            val target = if (closing) 1f else 0f
                            if (entry.slide.value != target) {
                                if (active) entry.slide.animateTo(target, tween(280))
                                else entry.slide.snapTo(target)
                            }
                            if (closing) host.finishClose(entry)
                        }
                        // 바로 아래 한 장만 함께 그린다. WebPageView에도 drawn을 전달해야
                        // 부모의 실제 Android View가 GONE이 되지 않아 기존 DOM과 스크롤이 보인다.
                        val drawn = visible || (active && !host.loginVisible && moving &&
                            index == host.entries.lastIndex - 1)
                        val visibilityModifier = Modifier
                            .graphicsLayer {
                                alpha = if (drawn) 1f else 0f
                                translationX = entry.slide.value * size.width
                            }
                            .background(MaterialTheme.colorScheme.surface)
                            .semantics { if (!visible || moving) hideFromAccessibility() }
                        var headerHeight by remember { mutableIntStateOf(0) }
                        val glass = entry.page.topGlass
                        LaunchedEffect(glass, headerHeight) { entry.page.setHeaderObscured(if (glass) headerHeight else 0) }
                        Box(Modifier
                            .fillMaxSize()
                            .then(visibilityModifier)) {
                            if (index == 0 && hasRootHeader) {
                                // 사용자에게는 entries.size == 1 && !loginVisible일 때만 보인다.
                                // 숨겨진 부모도 같은 composition/레이아웃 구조를 유지한다.
                                WebRootTopBar(
                                    modifier = Modifier.zIndex(1f).onSizeChanged { headerHeight = it.height },
                                    competition = competitionRoot,
                                    statusBarHeight = if (fullHeightRoot) topInset else 0.dp,
                                    tint = tint ?: headerTint,
                                    glass = glass,
                                    dimmed = entry.page.sheetDimmed,
                                    enabled = visible && !host.preparing && !host.preparationFailed &&
                                        host.surface == null && host.fileRequest == null,
                                    loggedIn = loggedIn,
                                    hasUnread = hasUnread,
                                    onNotifications = {
                                        model.recordUiClick(if (competitionRoot) "competition.notification_button" else "home.notification_button")
                                        host.openNativeSubview("/community/notifications")
                                    },
                                    onSearch = {
                                        model.recordUiClick("home.search_button")
                                        host.openNativeSubview("/community/search")
                                    },
                                )
                            }
                            // 바깥 Column은 스크롤하지 않는다. 서브뷰에는 헤더가 없으므로
                            // 이 본문이 상단 바 영역까지 포함한 남은 전체 높이를 사용한다.
                            Box(Modifier
                                .fillMaxSize()
                                .padding(top = with(density) { if (isPost) 0.dp else if (fullHeightRoot && index > 0) topInset else (if (glass) 0 else headerHeight).toDp() })) {
                                RefreshableWebPage(
                                    page = entry.page, visible = drawn, enabled = pullToRefreshEnabled,
                                    inputAllowed = visible && !moving && !imeVisible && !host.preparing && host.surface == null &&
                                        host.fileRequest == null && !entry.page.backGuard && !entry.page.sheetOpen,
                                    detail = index > 0 || (!useCommunityRoot && !competitionRoot),
                                    competition = index == 0 && competitionRoot,
                                    headerOverlapPx = if (glass) headerHeight else 0,
                                    headerTint = entry.page.headerTint?.let { Color(it) } ?: headerTint,
                                    onRefreshStarted = {
                                        // 탭 루트의 당겨서 새로고침만 이름 없는 누름으로 남긴다(iOS ui_click).
                                        if (index == 0) when {
                                            useCommunityRoot && initialPath == "/" -> "home.pull_refresh"
                                            competitionRoot -> "competition.pull_refresh"
                                            else -> null
                                        }?.let(model::recordUiClick)
                                    },
                                ) { bandVisible ->
                                    // 오류 화면이 사용자에게 보일 때 한 번 남긴다(iOS WebAnalytics.loadFailed). 미리 만든 탭의 실패는
                                    // 그 탭을 열 때, 당겨서 새로고침 · 문서 이동 실패도 오류 화면이 뜨면 남는다.
                                    val recovering = entry === recoveryEntry
                                    if (visible && !recovering && entry.page.failed) LaunchedEffect(entry.page, active) {
                                        if (active) entry.page.run { model.recordWebLoadFailed(document.id, document.generation, failureCode) }
                                    }
                                    if (visible && (recovering || (entry.page.loading && !entry.page.loadingFromPull && !bandVisible))) WebLoading()
                                    if (visible && !recovering && entry.page.failed && !bandVisible) {
                                        val termination = entry.page.failure as? WebLoadFailure.RendererGone
                                        // 등록 후 같은 WebView가 상세로 이동할 수 있어 최초 주소 대신 현재 경로를 본다.
                                        val editorLost = index > 0 && termination != null && isEditor(entry.page.currentUrl)
                                        WebFailure(
                                            failureMessage(entry.page.failure),
                                            retry = if (editorLost) null else ({ host.retry(entry.page) }),
                                            showLostDraft = editorLost && termination?.hadDraft == true,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // 이동 중 드러난 목록이나 퇴장 중인 상세가 새 터치 스트림을 받지 않게 한다.
                if (moving) Spacer(Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                })
                if (host.preparing) WebLoading()
                if (host.preparationFailed) WebFailure(
                    failureMessage(host.preparationFailure),
                    { host.prepare() }
                )
            }
        }
        if (active && host.loginVisible) Surface(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalWebLoginEntry provides host.loginEntry) { loginContent(host::completeLogin) }
        }
    }
    if (active && !(suppressLoginPrompt && host.surface is WebSurface.Login)) WebNativeSurfaces(host)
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
private fun failureMessage(kind: WebLoadFailure?) = stringResource(
    if (kind == WebLoadFailure.Connection) R.string.web_connection_error else R.string.web_document_error
)

@Composable
private fun WebFailure(message: String, retry: (() -> Unit)?, modifier: Modifier = Modifier, showLostDraft: Boolean = false) {
    Surface(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(message)
            if (showLostDraft) Text(stringResource(R.string.web_lost_draft))
            if (retry != null) {
                WebRetryButton(onClick = retry, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}

/**
 * 문서와 일반 웹 화면이 같은 재시도 문구와 회색 버튼을 사용한다.
 * iOS의 기본 높이 38에 맞추되, 시스템 글꼴을 키우면 문구에 맞게 버튼도 커질 수 있다.
 * 다시 불러올 대상은 각 화면이 전달한 콜백에서 결정한다.
 */
@Composable
internal fun WebRetryButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    NeutralButton(
        text = stringResource(R.string.web_retry),
        onClick = onClick,
        modifier = modifier.heightIn(min = 38.dp),
        verticalPadding = 0.dp,
    )
}
