package kr.bjj_oss.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kr.bjj_oss.MainActivity
import kr.bjj_oss.R
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PushNotifications @Inject constructor(@ApplicationContext private val context: Context) {
    /** 앱 시작 때 생성해 백그라운드 notification 메시지도 같은 기본 채널을 사용하게 한다. */
    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.push_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.push_channel_description)
                },
            )
        }
    }

    fun canDisplay(): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 26 || context.getSystemService(NotificationManager::class.java)
                .getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE)

    /**
     * notification+data의 포그라운드, data-only의 포그라운드/백그라운드를 처리한다.
     * 백그라운드 notification+data는 Firebase SDK가 표시하므로 이 함수를 추가 호출하지 않는다.
     * 이미지 다운로드·API 요청 없이 callback 내에서 즉시 게시하고, 수신만으로 화면을 열지 않는다.
     */
    fun show(message: RemoteMessage) {
        createChannel()
        if (!canDisplay()) return
        val title = message.notification?.title ?: message.data["title"]
        val body = message.notification?.body ?: message.data["body"]
        // 조용한 동기화 메시지를 빈 시스템 알림으로 바꾸지 않는다.
        if (title.isNullOrBlank() && body.isNullOrBlank()) return
        val key = message.messageId ?: UUID.randomUUID().toString()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            // extras는 PendingIntent 동일성 비교에 포함되지 않는다. 고유 data URI로 다른 알림의
            // 클릭 목적지가 마지막 알림의 extras로 덮이는 것을 방지하며 외부 URL로 사용하지 않는다.
            data = Uri.Builder().scheme("oss-push").authority("notification").appendPath(key).build()
            putExtra("type", message.data["type"])
            // SDK가 직접 표시한 알림과 같은 댓글 위치를 탭 Intent에 보존한다.
            putExtra("commentId", message.data["commentId"])
            putExtra("data", message.data["data"])
            // 알림 종류(서버 FcmPushType). 앱을 연 기록(push_open notice_type)에만 쓴다.
            putExtra("pushType", message.data["pushType"])
        }
        val click = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(click).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        // 권한 검사 직후 OS에서 권한을 회수하는 경쟁도 앱 종료로 이어지지 않게 한다.
        try { NotificationManagerCompat.from(context).notify(key, 0, notification) }
        catch (_: SecurityException) { /* 다음 앱 복귀에서 현재 권한을 다시 확인한다. */ }
    }

    fun clear() = NotificationManagerCompat.from(context).cancelAll()

    companion object {
        // 서버 android.notification.channel_id와 맞추며 생성 후 사용자 중요도 설정은 덮지 않는다.
        const val CHANNEL_ID = "oss_activity"
    }
}
