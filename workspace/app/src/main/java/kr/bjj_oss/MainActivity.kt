package kr.bjj_oss

import kr.bjj_oss.webview.ContentCreatedKind
import kotlinx.coroutines.delay
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Bundle
import android.content.Intent
import androidx.activity.viewModels
import androidx.window.layout.WindowMetricsCalculator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.hilt.navigation.compose.hiltViewModel
import android.Manifest
import android.os.Build
import androidx.compose.runtime.collectAsState
import kr.bjj_oss.push.PushNavigationViewModel
import kr.bjj_oss.push.PushSyncWorker
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kr.bjj_oss.ui.belt.BeltGreetingDuration
import kr.bjj_oss.ui.belt.BeltGreetingScene
import kr.bjj_oss.ui.belt.LocalBeltFold
import kr.bjj_oss.ui.belt.beltGreeting
import kr.bjj_oss.ui.belt.beltHomeProgress
import kr.bjj_oss.ui.belt.rememberBeltMotionEnabled
import kr.bjj_oss.ui.belt.rememberBeltTime
import kr.bjj_oss.ui.belt.rememberWindowFold
import kr.bjj_oss.ui.belt.selectBeltGreeting
import kr.bjj_oss.ui.insets.StatusBarBackground
import kr.bjj_oss.ui.components.MainBottomNavigationBar
import kr.bjj_oss.ui.components.DockTab
import kr.bjj_oss.ui.components.DockScrollToTop
import kr.bjj_oss.ui.navigation.TabDockController
import kr.bjj_oss.ui.navigation.LocalWebBeltLoginEntry
import kr.bjj_oss.ui.navigation.MainTabHost
import kr.bjj_oss.ui.navigation.NavigationAnalyticsViewModel
import kr.bjj_oss.ui.navigation.selectMainTab
import kr.bjj_oss.push.pendingTab
import kr.bjj_oss.competition.navigation.CompetitionDestination
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableLongStateOf
import kr.bjj_oss.ui.navigation.AppNavHost
import kr.bjj_oss.ui.update.AppUpdateViewModel
import kr.bjj_oss.ui.update.RequiredUpdateDialog
import kr.bjj_oss.ui.update.openAppStore
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.ui.routes.HomeGraph
import kr.bjj_oss.ui.routes.LoginGraph
import kr.bjj_oss.ui.routes.SplashScreen
import kr.bjj_oss.ui.routes.ProfileGraph
import kr.bjj_oss.ui.routes.ProfileScreen
import kr.bjj_oss.ui.routes.ModifyProfileScreen
import kr.bjj_oss.ui.routes.HomeScreen
import kr.bjj_oss.ui.routes.NickNameScreen
import kr.bjj_oss.ui.theme.JiuJitsuPjtTheme
import dagger.hilt.android.AndroidEntryPoint
import kr.bjj_oss.profile.screen.CompetitionEditorDestination
import kr.bjj_oss.profile.screen.PublicProfileDestination

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val pushNavigation: PushNavigationViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        // 시스템은 매니페스트의 Starting 테마로 시작 창을 이미 구성했다. Activity가 뷰를 만들기 전에
        // 기존 라이트 테마로 복원해 WebView와 일반 화면에 시작 창의 색상이 남지 않게 한다.
        // 네트워크 응답까지 시작 창을 유지하면 BeltSplash의 연결 오류와 업데이트 안내가 가려지므로
        // 첫 프레임이 준비되는 즉시 시스템이 시작 창을 제거하도록 기본 동작을 유지한다.
        setTheme(R.style.Theme_JiuJitsuPjt)
        super.onCreate(savedInstanceState)
        applyOrientationPolicy()
        // 재생성에서는 SavedStateHandle의 미소비 클릭을 복원한다. 원래 Intent를 다시 읽으면
        // 이미 방문한 상세를 회전/프로세스 복원 때 중복으로 열 수 있다.
        if (savedInstanceState == null) acceptEntry(intent)
        enableEdgeToEdge()
        setContent {
            JiuJitsuPjtTheme {
                AppRoot()
            }
        }
    }

    private fun acceptEntry(intent: Intent) {
        val push = pushNavigation.accept(intent)
        fun contentOf(path: String) = when {
            Regex("/community/[1-9][0-9]*").matches(path) -> "post"
            Regex("/community/balance/[1-9][0-9]*").matches(path) -> "balance_game"
            Regex("/competition/[1-9][0-9]*").matches(path) -> "competition"
            else -> null
        }
        if (push != null) {
            // 이동할 곳이 없는 푸시도 연 것으로 센다 — content_type만 비운다(iOS push_open).
            (application as App).noteEntry("push", push.path?.let(::contentOf), push.noticeType)
            return
        }
        // 공유 링크 · 앱 주소. utm은 앱 주소면 안에 실린 https 주소에서 읽는다(iOS openSource(of:)).
        val link = pushNavigation.acceptLink(intent) ?: return
        val content = contentOf(link.path.substringBefore('?')) ?: return
        val source = when {
            link.utmMedium == "share" -> "share_link"
            link.viaAppScheme -> "scheme"
            else -> "deeplink"
        }
        (application as App).noteEntry(source, content)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptEntry(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 매니페스트 configChanges로 회전 · 접기 · 펼치기와 다크 모드 · 글꼴 · 디스플레이 크기 · 언어 변경은
        // 재생성 없이 이곳으로 온다. 재생성되면 홈 · 대회 WebView가 파기돼 보던 화면과 입력이 사라진다.
        applyOrientationPolicy()
    }

    /**
     * 폰만 세로로 고정한다. 현재 창이 아니라 기기의 최대 창으로 판정해 큰 화면에서
     * 멀티 윈도우로 창을 좁혀도 세로로 잠기지 않는다. 매니페스트 screenOrientation은
     * Android 15 이하 큰 화면에서 레터박스를 만들므로 쓰지 않는다.
     */
    private fun applyOrientationPolicy() {
        val bounds = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds
        val density = resources.displayMetrics.density
        val orientation = phoneLockedOrientation(bounds.width() / density, bounds.height() / density)
        if (requestedOrientation != orientation) requestedOrientation = orientation
    }

    override fun onStart() {
        super.onStart()
        // OS 설정에서 알림을 다시 허용한 경우와 네트워크 복구도 재확인한다.
        PushSyncWorker.enqueue(this)
    }
}

@Composable
fun AppRoot(
    pushNavigation: PushNavigationViewModel = hiltViewModel(),
    navigationAnalytics: NavigationAnalyticsViewModel = hiltViewModel(),
    appUpdate: AppUpdateViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val fold by rememberWindowFold(LocalContext.current.findActivity() as? ComponentActivity)
    val motion = rememberBeltMotionEnabled()
    // 인사가 없는 상태는 -1이다. 유효한 인덱스에는 화자와 문구 선택이 모두 들어 있어
    // 회전이나 접힘으로 Activity가 다시 만들어져도 인사 내용을 다시 고를 필요가 없다.
    var greetingIndex by rememberSaveable { mutableIntStateOf(-1) }
    val startGreeting: () -> Unit = remember(motion) {
        { if (motion.value && greetingIndex < 0) greetingIndex = selectBeltGreeting() }
    }
    val greetingTime = if (greetingIndex >= 0 && motion.value) {
        rememberBeltTime(enabled = true, limit = BeltGreetingDuration)
    } else null
    // 앱 루트에서는 완료 여부만 읽고, 프레임 값은 장면의 Canvas와 홈 레이어에서 읽는다.
    // 완료되거나 도중에 모션이 꺼지면 인사 상태를 비워 홈을 바로 사용할 수 있게 한다.
    val greetingFinished by remember(greetingTime) {
        derivedStateOf { greetingTime == null || greetingTime.value >= BeltGreetingDuration }
    }
    LaunchedEffect(greetingFinished, greetingIndex) {
        if (greetingFinished && greetingIndex >= 0) greetingIndex = -1
    }
    val greetingVisible = greetingTime != null && !greetingFinished
    // 홈을 먼저 구성하므로 인사가 보이는 동안에는 뒤로가기가 그 홈에 전달되지 않게 한다.
    BackHandler(enabled = greetingVisible) {}
    val webTints = remember { mutableStateMapOf<DockTab, Color?>() }
    val webFullscreen = remember { mutableStateMapOf<DockTab, Boolean>() }
    // 경로/딥링크/로그인 복귀도 같은 선택 상태로 수렴한다. 도크 클릭에서만 초기화하지 않는다.
    var savedTab by rememberSaveable { mutableStateOf(DockTab.Home.name) }
    val dock = remember { TabDockController(DockTab.valueOf(savedTab)) }
    var mainMounted by rememberSaveable { mutableStateOf(false) }
    var homeScrollToken by remember { mutableLongStateOf(0L) }
    var competitionScrollToken by remember { mutableLongStateOf(0L) }
    var headerRefreshToken by remember { mutableLongStateOf(0L) }
    var profileObscured by remember { mutableStateOf(false) }
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val receivedPush by pushNavigation.pending.collectAsState()
    val updateRequiredFrom by appUpdate.requiredFrom.collectAsStateWithLifecycle()
    // 꼭 필요한 업데이트 안내 중엔 푸시를 홈 · 목적지에 넘기지 않고 남겨 둔다(안내 밑에서 상세가 열려 소비되지 않게).
    val pendingPush = receivedPush.takeIf { updateRequiredFrom == null }
    val homeReady = destination?.hierarchy?.any { it.hasRoute(HomeGraph::class) } == true
    // 네이티브 설정 상세/프로필 편집 등 HomeGraph 밖에서도 클릭은 처리한다.
    // 부트스트랩과 진행 중인 로그인·가입만 완료를 기다려 사용자 입력을 보존한다.
    // 켜 둔 앱이 다시 보일 때 꼭 필요한 업데이트만 다시 확인한다. 스플래시는 직접 확인하므로 건너뛴다(iOS와 같음).
    // 첫 구성에서는 목적지가 아직 null이라, 목적지가 정해지는 순간에 한 번 더 본다 — 프로세스 복원으로 홈이
    // 바로 열린 경우다. 스플래시에서 홈으로 넘어갈 때는 키가 그대로라 돌지 않는다.
    val outsideSplash = destination != null && !destination.hasRoute(SplashScreen::class)
    val currentOutsideSplash by rememberUpdatedState(outsideSplash)
    LifecycleStartEffect(appUpdate, destination != null) {
        if (currentOutsideSplash) appUpdate.recheckOnResume()
        onStopOrDispose { }
    }
    // 탭 이동은 지금 화면을 저장 없이 꺼낼 수 있다. 꺼내도 잃을 게 없는 화면(탭 루트 · 보기 전용 · 바로 저장되는 설정)에서만
    // 탭으로 옮겨 연다. 그 밖(스플래시, 로그인 · 가입, 설정 로그인 창, 학원 · 스타일 · 닉네임 수정, 대회 기록, 내 프로필 편집,
    // 내 활동 · 차단 목록 웹의 글 수정 등)은 화면을 닫을 때까지 보류한다. iOS는 그 위에 상세를 쌓지만 Android 탭 웹은
    // 네이티브 화면 아래에 있어 쌓을 수 없다. 로그인 화면은 AppNavHost가 게스트로 넘기며 푼다.
    val canRoutePush = destination != null && ROUTABLE_DESTINATIONS.any { destination.hasRoute(it) }
    val context = LocalContext.current
    val permissionReplies = remember { mutableListOf<(Boolean) -> Unit>() }
    val history = remember(context) { context.getSharedPreferences("push_permission", Context.MODE_PRIVATE) }
    val notifications = context.getSystemService(android.app.NotificationManager::class.java)
    var permissionPending by rememberSaveable { mutableStateOf(false) }
    var showNotificationSettings by remember { mutableStateOf(false) }
    val analytics = (context.applicationContext as App).analytics
    var permissionTrigger by rememberSaveable { mutableStateOf<String?>(null) }
    val sessions = (context.applicationContext as App).sessions
    val clearingSession by sessions.isClearingSession.collectAsState()
    val revision by sessions.revision.collectAsState(initial = null)
    var scheduled by remember(destination, revision, clearingSession) { mutableStateOf<ContentPrompt?>(null) }
    var visiblePrompt by remember(destination, revision, clearingSession) { mutableStateOf<ContentPrompt?>(null) }
    fun canPrompt() = Build.VERSION.SDK_INT >= 33 && !sessions.isClearingSession.value &&
        !permissionPending && !showNotificationSettings &&
        (!history.getBoolean("requested", false) || history.getBoolean("home_follow_up", false)) &&
        !notifications.areNotificationsEnabled() && history.getInt("later_count", 0) < 3 &&
        System.currentTimeMillis() >= history.getLong("prompt_after", 0L)

    LaunchedEffect(scheduled) {
        val prompt = scheduled ?: return@LaunchedEffect
        delay(prompt.reason.delayMillis)
        if (canPrompt() && prompt.eligible()) visiblePrompt = prompt
        scheduled = null
    }
    fun finishSettingsPrompt(action: String) {
        permissionTrigger?.let { analytics.record("push_settings_prompt", mapOf("action" to action, "trigger" to it)) }
        showNotificationSettings = false
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionPending = false
        PushSyncWorker.enqueue(context)
        val enabled = notifications.areNotificationsEnabled()
        analytics.setUserProperty("push_enabled", enabled.toString())
        permissionTrigger?.let {
            analytics.record("push_permission_result", mapOf("result" to if (enabled) "granted" else "denied", "trigger" to it))
        }
        val replies = permissionReplies.toList()
        permissionReplies.clear()
        replies.forEach { reply -> reply(enabled) }
        if (!enabled && replies.isNotEmpty()) showNotificationSettings = true
    }
    fun requestNotifications(reply: ((Boolean) -> Unit)?, trigger: String, fromContent: Boolean = false) {
        scheduled = null
        visiblePrompt = null
        if (permissionPending) {
            reply?.let(permissionReplies::add)
            return
        }
        permissionTrigger = trigger
        val enabled = notifications.areNotificationsEnabled()
        // 이전 버전의 홈 진입 요청에서 허용하지 않은 기기만 안내에서 직접 한 번 더 요청할 수 있다.
        val followUp = fromContent && history.getBoolean("home_follow_up", false)
        if (enabled || Build.VERSION.SDK_INT < 33 || (history.getBoolean("requested", false) && !followUp)) {
            reply?.invoke(enabled)
            if (!enabled && reply != null) showNotificationSettings = true
            return
        }
        reply?.let(permissionReplies::add)
        history.edit().putBoolean("requested", true).remove("home_follow_up").apply()
        permissionPending = true
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    visiblePrompt?.takeIf { it.eligible() && !clearingSession }?.let { prompt ->
        ContentNotificationSheet(prompt.reason, onAllow = {
            requestNotifications(null, prompt.reason.trigger, fromContent = true)
        }, onLater = {
            visiblePrompt = null
            history.edit().putInt("later_count", history.getInt("later_count", 0) + 1)
                .putLong("prompt_after", System.currentTimeMillis() + java.util.concurrent.TimeUnit.DAYS.toMillis(7))
                .apply()
        })
    }
    if (showNotificationSettings) androidx.compose.material3.AlertDialog(
        onDismissRequest = { finishSettingsPrompt("later") },
        text = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.bridge_notifications_disabled)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            finishSettingsPrompt("open_settings")
            context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.bridge_notification_settings)) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { finishSettingsPrompt("later") }) {
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
        } },
    )
    LaunchedEffect(pendingPush, canRoutePush, destination) {
        if (pendingPush != null && canRoutePush) {
            greetingIndex = -1
            // 대회 상세는 대회 탭, 그 밖은 홈 탭에서 연다(iOS AppTabFeature). 다른 곳에 있었다면 그 탭 entry를
            // 되살린다. 상세 WebView 생성은 그 탭 컨테이너가 세션/문서 준비를 마친 후 수행하고 그때 클릭을 소비한다.
            val tab = pendingTab(pendingPush)
            val root = if (tab == DockTab.Competition) CompetitionDestination::class else HomeScreen::class
            if (destination?.hasRoute(root) != true) {
                navController.selectMainTab(tab)
                // 대회 탭에서 작성자 프로필을 연 채 떠났으면 저장된 스택이 그 화면까지 되살아나 탭 웹이 가려진다.
                // 보기 전용인 프로필만 닫는다. 대회 기록 같은 입력 화면이 되살아나면 남겨 두고, 닫으면 그때 연다(위 canRoutePush).
                // 홈은 popUpTo 대상이라 이미 루트다.
                while (tab == DockTab.Competition &&
                    navController.currentDestination?.hasRoute(PublicProfileDestination::class) == true &&
                    navController.popBackStack()) Unit
            }
        }
    }

    val rootDestination = destination?.let {
        it.hasRoute(HomeScreen::class) || it.hasRoute(ProfileScreen::class) || it.hasRoute(CompetitionDestination::class)
    } == true
    val activeWebFullscreen = when {
        destination?.hasRoute(HomeScreen::class) == true -> webFullscreen[DockTab.Home] == true
        destination?.hasRoute(CompetitionDestination::class) == true -> webFullscreen[DockTab.Competition] == true
        else -> false
    }
    SideEffect {
        if (homeReady) mainMounted = true
        when {
            destination?.hasRoute(HomeScreen::class) == true -> dock.select(DockTab.Home)
            destination?.hasRoute(CompetitionDestination::class) == true -> dock.select(DockTab.Competition)
            destination?.hasRoute(ProfileScreen::class) == true -> dock.select(DockTab.My)
        }
        savedTab = dock.selected.name
        dock.updateRootVisibility(rootDestination && !activeWebFullscreen && !profileObscured)
    }
    val density = LocalDensity.current
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // iOS의 B-17은 홈 인디케이터 전용 보정이다. Android는 버튼/제스처 영역 위로 8dp 보호한다.
    val dockBottomGap = navigationBottom + 8.dp
    val dockHeight = maxOf(54.dp, with(density) { MaterialTheme.typography.headlineSmall.fontSize.toDp() * 1.25f + 38.dp }) + 8.dp
    val reservedHeight = dockBottomGap + dockHeight + 4.dp
    val circleBottom = maxOf(reservedHeight - 48.dp, navigationBottom + 4.dp)
    val nativeBackdropLayer = rememberGraphicsLayer()
    // WebView의 GL 콘텐츠는 기록하지 않고 네이티브 MY 탭만 backdrop을 제공한다.
    val backdrop = if (dock.selected == DockTab.My) nativeBackdropLayer else null
    val scrollToTop: () -> Unit = {
        if (dock.rootInFront) when (dock.selected) {
            DockTab.Home -> homeScrollToken++
            DockTab.Competition -> competitionScrollToken++
            DockTab.My -> Unit
        }
    }
    // 맨 위로 버튼(도크 · 원형)은 이름 없는 누름으로 남긴다(iOS ui_click, MY는 없음).
    val scrollToTopTapped: () -> Unit = {
        when (dock.selected) {
            DockTab.Home -> "home.scroll_top"
            DockTab.Competition -> "competition.scroll_top"
            DockTab.My -> null
        }?.let(navigationAnalytics::recordUiClick)
        scrollToTop()
    }

    var profileDarkIcons by remember { mutableStateOf(false) }
    val isProfile = destination?.hasRoute(ProfileScreen::class) == true || destination?.hasRoute(
        ModifyProfileScreen::class
    ) == true
    val webBeltLoginEntry = remember { mutableStateOf<NavBackStackEntry?>(null) }
    val webBeltLoginVisible = webBeltLoginEntry.value != null
    val destinationEdge = rememberEdgeBehavior(destination)
    val edge = when {
        webBeltLoginVisible -> EdgeBehavior.Extend
        activeWebFullscreen -> EdgeBehavior.PadSystemBars
        else -> destinationEdge
    }

    // (선택) 아이콘 밝기 정책: 예시로 배경이 밝은 홈탭에 어두운 아이콘, 컨텐츠가 어두운 상세에 밝은 아이콘
    val rootWebTint = webTints[dock.selected]?.takeIf { rootDestination && !activeWebFullscreen }
    val styleEditor = destination?.hasRoute(kr.bjj_oss.ui.routes.ModifyMyStyleScreen::class) == true
    val statusIconsDark = !webBeltLoginVisible && !styleEditor && !greetingVisible && if (rootWebTint != null) dock.selected != DockTab.Home && rootWebTint.luminance() > 0.45f else if (isProfile) profileDarkIcons else when (edge) {
        EdgeBehavior.Extend -> false // 배경 어두움 가정
        EdgeBehavior.PadStatusOnly -> true  // 배경 밝음 가정
        EdgeBehavior.PadSystemBars -> true
    }
    val navIconsDark = !styleEditor && !greetingVisible && destination?.hasRoute(SplashScreen::class) != true
    EdgeToEdgeChrome(
        darkIconsOnStatusBar = statusIconsDark,
        darkIconsOnNavBar = navIconsDark
    )

    // 핵심: 화면별 insets를 다르게
    val contentInsets = when (edge) {
        EdgeBehavior.Extend -> WindowInsets(0, 0, 0, 0)
        EdgeBehavior.PadStatusOnly -> WindowInsets.statusBars
        EdgeBehavior.PadSystemBars -> WindowInsets.systemBars
    }

    // 시스템 바는 app만 소유한다. 투명 상태바 뒤에 흰 배경을 그리되, 실제 상태바 높이는
    // 런타임 inset으로 계산한다. 이 배경은 padding을 추가하지 않으므로 Scaffold에서 전달한
    // systemBars inset과 중복되지 않는다. 벨트 로그인 중에는 장면 자체가 상태바 뒤에 그려진다.
    // 앱에서 관찰한 힌지를 시작·로그인·인사에 공유한다. 각 장면이 자신의 제약으로 안전 영역을 결정한다.
    CompositionLocalProvider(LocalWebBeltLoginEntry provides webBeltLoginEntry, LocalBeltFold provides fold, kr.bjj_oss.web.LocalContentCreated provides { kind, eligible ->
        if (visiblePrompt == null && canPrompt() && eligible()) {
            val reason = when (kind) {
                ContentCreatedKind.POST, ContentCreatedKind.COMMENT -> ContentPromptReason.Content
                ContentCreatedKind.VOTE -> ContentPromptReason.Vote
            }
            scheduled = ContentPrompt(reason, eligible)
        }
    }, kr.bjj_oss.web.LocalWebNotificationPermission provides { trigger, reply -> requestNotifications(reply, trigger) }) {
        Box(Modifier.fillMaxSize()) {
            if (greetingVisible && greetingTime != null) {
                BeltGreetingScene(beltGreeting(greetingIndex), greetingTime, Modifier.fillMaxSize())
            }
            val homeLayer = if (greetingVisible && greetingTime != null) {
                // 실제 홈과 하단 탭을 함께 올린다. 창 높이가 바뀌어도 진행률은 유지하고 이동 거리만
                // 새 높이에 맞춘다. 전환 중에는 홈의 접근성 노출을 제한한다.
                Modifier
                    .clearAndSetSemantics {}
                    .graphicsLayer {
                        val progress = beltHomeProgress(greetingTime.value)
                        translationY = size.height * (1f - progress)
                        val radius = (28f * (1f - progress)).dp
                        shape = RoundedCornerShape(topStart = radius, topEnd = radius)
                        clip = true
                    }
            } else Modifier
            Box(homeLayer.clipToBounds()) {
                Scaffold(
                    contentWindowInsets = contentInsets,
                ) { innerPadding ->
                    Box(Modifier.fillMaxSize()) {
                        if (mainMounted) MainTabHost(
                            nav = navController, dock = dock, rootDestination = rootDestination,
                            padding = innerPadding, reservedHeight = reservedHeight,
                            greetingVisible = greetingVisible, homeScrollToken = homeScrollToken,
                            competitionScrollToken = competitionScrollToken, headerRefreshToken = headerRefreshToken,
                            onRootTint = { tab, color -> webTints[tab] = color },
                            onWebFullscreenChanged = { tab, fullscreen -> webFullscreen[tab] = fullscreen },
                            onProfileObscured = { profileObscured = it },
                            onProfileHeaderAppearanceChanged = { profileDarkIcons = it },
                            pendingPush = pendingPush, onPushConsumed = pushNavigation::consume,
                            nativeBackdrop = nativeBackdropLayer,
                        )
                        AppNavHost(
                            nav = navController,
                            analyticsObscured = greetingVisible || profileObscured && isProfile,
                            settingsFeedbackPadding = if (rootDestination) PaddingValues(bottom = reservedHeight) else innerPadding,
                            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
                            padding = innerPadding,
                            onStartupAuthenticated = startGreeting,
                            onUpdateRequired = appUpdate::requiredOnLaunch,
                            onProfileHeaderAppearanceChanged = { profileDarkIcons = it },
                            pendingPush = pendingPush, onPushConsumed = pushNavigation::consume,
                        )
                    }
                }
                // Scaffold.bottomBar 대신 본문 위에 겹친다. 스크롤로 숨겨져도 예약 높이는 바꾸지 않는다.
                MainBottomNavigationBar(
                    selectedTab = dock.selected, shown = dock.barShown, showsTopItem = dock.showsTopItem,
                    onTabSelected = { tab ->
                        // 탭 바 MY는 늘, 홈 · 대회는 이미 보던 탭을 다시 누를 때만 남긴다(iOS ui_click).
                        when {
                            tab == DockTab.My -> "tab_bar.my"
                            tab != dock.selected -> null
                            tab == DockTab.Home -> "home.tab_reselect"
                            else -> "competition.tab_reselect"
                        }?.let(navigationAnalytics::recordUiClick)
                        if (tab == dock.selected) {
                            scrollToTop()
                        } else {
                            if (tab == DockTab.Competition) headerRefreshToken++
                            navController.selectMainTab(tab)
                        }
                    },
                    onScrollToTop = scrollToTopTapped, backdrop = backdrop, bottomGap = dockBottomGap,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(bottom = dockBottomGap)
                        .fillMaxWidth().height(dockHeight),
                )
                DockScrollToTop(
                    shown = dock.circleShown, backdrop = backdrop, onClick = scrollToTopTapped, bottomGap = circleBottom,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(end = 12.dp, bottom = circleBottom),
                )
            }
            if (activeWebFullscreen && !webBeltLoginVisible && !greetingVisible) StatusBarBackground(color = Color.White)
            if (rootDestination && dock.selected != DockTab.Home && !activeWebFullscreen && !webBeltLoginVisible && !greetingVisible) webTints[dock.selected]?.let { StatusBarBackground(color = it) }
            if (greetingVisible) {
                // 전환이 끝나기 전에 드러난 홈에 터치가 닿지 않도록 별도 입력 레이어에서 소비한다.
                Box(Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    })
            }
        }
    }
    // 꼭 필요한 업데이트(#19). 스플래시 · 쓰던 화면 위에 띄우고 닫을 수 없다. 뒤로 가기는 앱을 닫는다.
    if (updateRequiredFrom != null) RequiredUpdateDialog(
        onUpdate = {
            appUpdate.updateTapped()
            context.openAppStore()
        },
        onBack = { context.findActivity()?.finish() },
    )
}

// 1) 화면별 E2E 정책
sealed interface EdgeBehavior {
    data object Extend : EdgeBehavior             // 상태바까지 확장 (패딩 없음)
    data object PadStatusOnly : EdgeBehavior      // 상태바 영역만 보호
    data object PadSystemBars : EdgeBehavior      // 상/하 시스템바 모두 보호
}

// 2) 현재 destination을 정책으로 매핑
@Composable
private fun rememberEdgeBehavior(dest: NavDestination?): EdgeBehavior {
    val isFullScreen = dest?.hierarchy?.any {
        it.hasRoute(LoginGraph::class) || it.hasRoute(ProfileGraph::class) || it.hasRoute(
            SplashScreen::class
        )
    } == true
    val isHomeTabs = dest?.hierarchy?.any { it.hasRoute(HomeGraph::class) } == true

    return when {
        dest?.hasRoute(ProfileScreen::class) == true || dest?.hasRoute(ModifyProfileScreen::class) == true -> EdgeBehavior.Extend
        dest?.hasRoute(kr.bjj_oss.ui.routes.ModifyMyStyleScreen::class) == true -> EdgeBehavior.PadSystemBars
        dest?.hasRoute(kr.bjj_oss.ui.routes.SettingScreen::class) == true -> EdgeBehavior.PadSystemBars
        dest?.hasRoute(PublicProfileDestination::class) == true -> EdgeBehavior.Extend
        isFullScreen -> EdgeBehavior.Extend        // 상세 화면: 뒤로 배경이 보여도 OK
        isHomeTabs -> EdgeBehavior.PadStatusOnly // 탭 루트들: 상단만 보호
        else -> EdgeBehavior.PadSystemBars
    }
}

// 3) 상태바/네비바 아이콘 대비 및 스크림도 화면별로 조정 (선택)
@Composable
private fun EdgeToEdgeChrome(
    darkIconsOnStatusBar: Boolean,
    darkIconsOnNavBar: Boolean,
    statusScrim: Color = Color.Transparent,
    navScrim: Color = Color.Transparent,
) {
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return
    LaunchedEffect(darkIconsOnStatusBar, darkIconsOnNavBar, statusScrim, navScrim) {
        activity.enableEdgeToEdge(
            statusBarStyle =
                if (darkIconsOnStatusBar)
                    SystemBarStyle.light(statusScrim.toArgb(), statusScrim.toArgb())
                else
                    SystemBarStyle.dark(statusScrim.toArgb()),
            navigationBarStyle =
                if (darkIconsOnNavBar)
                    SystemBarStyle.light(navScrim.toArgb(), navScrim.toArgb())
                else
                    SystemBarStyle.dark(navScrim.toArgb())
        )
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 보류한 링크 · 푸시를 받아 탭으로 옮겨도 되는 목적지(위 canRoutePush). */
private val ROUTABLE_DESTINATIONS = listOf(
    HomeScreen::class, CompetitionDestination::class, ProfileScreen::class, PublicProfileDestination::class,
    kr.bjj_oss.ui.routes.SettingScreen::class, kr.bjj_oss.setting.NotificationDestination::class,
    kr.bjj_oss.setting.AnalyticsDestination::class, kr.bjj_oss.setting.DocumentDestination::class,
)
