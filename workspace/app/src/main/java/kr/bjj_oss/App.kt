package kr.bjj_oss

import android.app.Application
import com.kakao.sdk.common.KakaoSdk
import dagger.hilt.android.HiltAndroidApp
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.push.PushNotifications
import kr.bjj_oss.push.PushSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class App: Application(), androidx.lifecycle.DefaultLifecycleObserver {
    @Inject lateinit var analytics: AppAnalytics
    @Inject lateinit var notifications: PushNotifications
    @Inject lateinit var launcherIcon: LauncherIcon
    @Inject lateinit var sessions: SessionRepository
    // Application 수명의 관찰자다. Activity 재생성마다 세션 collector가 중복되지 않는다.
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val entryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var firstLaunch = true
    private var waitingForEntry = false
    private var foreground = false
    private var pendingEntry: Pair<String, String>? = null
    private val reportOpen = Runnable {
        if (!waitingForEntry) return@Runnable
        waitingForEntry = false
        val entry = pendingEntry
        pendingEntry = null
        val state = if (firstLaunch) "cold" else "warm"
        firstLaunch = false
        val source = entry?.first ?: "icon"
        analytics.record("app_open", mapOf("from" to source, "app_state" to state))
        if (entry != null) {
            val params = mutableMapOf("content_type" to entry.second, "app_state" to state)
            if (source != "push") params["from"] = source
            analytics.record(if (source == "push") "push_open" else "deeplink_open", params)
        }
    }

    fun noteEntry(source: String, content: String) {
        if (foreground && !waitingForEntry) return
        pendingEntry = source to content
        if (waitingForEntry) reportOpen.run()
    }

    override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
        analytics.setUserProperty("push_enabled", notifications.canDisplay().toString())
        launcherIcon.cancelPendingChange()
        foreground = true
        waitingForEntry = true
        if (pendingEntry != null) reportOpen.run() else entryHandler.postDelayed(reportOpen, 1000)
    }

    override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
        reportOpen.run()
        launcherIcon.scheduleChange(applicationScope)
        foreground = false
        entryHandler.removeCallbacks(reportOpen)
    }

    override fun onCreate() {
        super<Application>.onCreate()

        // Init KAKAO SDK
        KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        notifications.createChannel()
        applicationScope.launch { sessions.handleSessionExpirations() }
        applicationScope.launch {
            // 최초 실행, 로그인 완료, 로그아웃/계정 변경을 같은 복구 경로로 전달한다.
            sessions.revision.collect { PushSyncWorker.enqueue(this@App) }
        }
    }
}
