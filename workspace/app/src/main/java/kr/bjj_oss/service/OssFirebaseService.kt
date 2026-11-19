package kr.bjj_oss.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.push.PushNotifications
import kr.bjj_oss.push.PushSyncWorker
import javax.inject.Inject

@AndroidEntryPoint
class OssFirebaseService : FirebaseMessagingService() {
    @Inject lateinit var notifications: PushNotifications
    @Inject lateinit var notices: NoticeRepository

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // 콜백 토큰 원문은 기록/작업 입력에 저장하지 않는다. Worker가 SDK의 최신 토큰을
        // 다시 읽고 현재 세션/권한/폐기 대기를 확인하므로 지연된 이전 계정 콜백도 안전하다.
        PushSyncWorker.enqueue(this)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        // 수신은 알림 표시와 미읽음 재조회 신호만 발생시킨다. 화면 이동은 클릭 Intent의 책임이다.
        notices.invalidateUnread()
        notifications.show(message)
    }
}
