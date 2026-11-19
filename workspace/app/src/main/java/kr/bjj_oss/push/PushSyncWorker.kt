package kr.bjj_oss.push

import android.content.Context
import androidx.work.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kr.bjj_oss.data.repository.PushRegistrationRepository
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** 작업 입력/Work DB에 FCM 토큰이나 회원 인증정보를 저장하지 않는다. 실행 시 현재 세션을 읽는다. */
class PushSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        val repository = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).pushRegistration()
        when (val result = repository.synchronize()) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure -> if (result.error.retryable) Result.retry() else Result.failure()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // 예외 원문에는 자격정보가 포함될 수 있다. 일시적 SDK/저장소 실패는 백오프로 복구한다.
        Result.retry()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun pushRegistration(): PushRegistrationRepository
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<PushSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            // 실행 중 새 토큰/세션 이벤트가 오면 마지막 이벤트도 다시 검사한다. KEEP은 실행 중
            // 이벤트를 버릴 수 있으므로 APPEND_OR_REPLACE로 실패/취소 체인까지 복구한다.
            WorkManager.getInstance(context).enqueueUniqueWork("push-registration", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
