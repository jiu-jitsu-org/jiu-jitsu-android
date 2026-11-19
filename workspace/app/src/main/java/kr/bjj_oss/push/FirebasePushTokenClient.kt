package kr.bjj_oss.push

import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kr.bjj_oss.data.repository.PushTokenClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import javax.inject.Inject
import javax.inject.Singleton

/** SDK cache를 읽어 최신 토큰을 얻는다. 오래된 onNewToken 콜백 값을 직접 서버에 보내지 않는다. */
@Singleton
class FirebasePushTokenClient @Inject constructor(private val notifications: PushNotifications) : PushTokenClient {
    override fun canDisplayNotifications() = notifications.canDisplay()
    override suspend fun token(): String {
        val messaging = FirebaseMessaging.getInstance()
        // manifest의 auto-init 기본값은 false다. 로그인/권한 확인 후에만 SDK 등록을 활성화한다.
        messaging.isAutoInitEnabled = true
        return sdkTask { messaging.token.awaitResult() }
    }
    override suspend fun deleteToken() {
        val messaging = FirebaseMessaging.getInstance()
        messaging.isAutoInitEnabled = false
        sdkTask { messaging.deleteToken().awaitResult() }
    }
    override fun clearNotifications() = notifications.clear()
}

/** SDK 대기 시간 초과는 작업/로그아웃 자체의 취소가 아닌 복구 가능한 SDK 실패로 전달한다. */
private suspend fun <T> sdkTask(block: suspend () -> T): T = try {
    withTimeout(15_000) { block() }
} catch (_: TimeoutCancellationException) {
    throw IOException("FCM operation timed out")
}

/** Task 자체는 취소 불가하므로 취소된 continuation에는 늦은 SDK 결과를 전달하지 않는다. */
private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) continuation.resume(task.result)
            else continuation.resumeWithException(task.exception ?: IllegalStateException("FCM task failed"))
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PushPlatformModule {
    @Provides
    fun tokenClient(client: FirebasePushTokenClient): PushTokenClient = client
}
