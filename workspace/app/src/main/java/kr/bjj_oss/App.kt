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
class App: Application() {
    @Inject lateinit var analytics: AppAnalytics
    @Inject lateinit var notifications: PushNotifications
    @Inject lateinit var sessions: SessionRepository
    // Application 수명의 관찰자다. Activity 재생성마다 세션 collector가 중복되지 않는다.
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        // Init KAKAO SDK
        KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        notifications.createChannel()
        applicationScope.launch { sessions.handleSessionExpirations() }
        applicationScope.launch {
            // 최초 실행, 로그인 완료, 로그아웃/계정 변경을 같은 복구 경로로 전달한다.
            sessions.revision.collect { PushSyncWorker.enqueue(this@App) }
        }
    }
}
