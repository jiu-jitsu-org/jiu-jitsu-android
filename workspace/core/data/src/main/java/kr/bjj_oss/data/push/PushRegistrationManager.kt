package kr.bjj_oss.data.push

import kr.bjj_oss.data.repository.PushTokenClient
import kr.bjj_oss.data.session.TokenSnapshot
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 영속 저장과 SDK를 분리하여 프로세스 재시작·계정 전환 경쟁을 JVM에서 검증한다. */
internal interface PushRegistrationStorage {
    suspend fun cachedToken(): String?
    suspend fun cacheToken(token: String?)
    suspend fun pendingDeletion(): Boolean
    suspend fun setPendingDeletion(pending: Boolean)
    suspend fun deviceId(): String
}

/**
 * 토큰 등록과 세션 교체는 같은 잠금을 사용한다. HTTP에는 잠금 안에서 얻은 세션의
 * accessToken을 명시적으로 전달하므로, 계정 A의 작업이 B의 인증 헤더로 전송되지 않는다.
 * 성공 중복 키는 현재 프로세스의 (세션 세대, SDK 토큰)이며 재시작하면 서버 upsert로 복원한다.
 */
internal class PushRegistrationManager(
    private val storage: PushRegistrationStorage,
    private val client: PushTokenClient,
    private val snapshot: suspend () -> TokenSnapshot,
    private val register: suspend (TokenSnapshot, String, String) -> AppResult<Unit>,
    private val logout: suspend (TokenSnapshot, String?) -> Unit,
) {
    private val mutex = Mutex()
    private var registered: Pair<Long, String>? = null

    suspend fun synchronize(): AppResult<Unit> = mutex.withLock {
        // 로그아웃 후 오프라인 SDK 폐기가 남아 있으면 게스트 상태에서도 먼저 재시도한다.
        if (!finishDeletion()) return@withLock retryableFailure()
        val session = snapshot()
        if (session.accessToken.isNullOrBlank() || !client.canDisplayNotifications()) {
            return@withLock AppResult.Success(Unit)
        }
        try {
            val sdkToken = try {
                client.token().takeIf(String::isNotBlank)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val token = sdkToken ?: storage.cachedToken().orEmpty()
            if (token.isBlank()) return@withLock retryableFailure()
            if (registered == (session.revision to token)) {
                return@withLock if (sdkToken == null) retryableFailure() else AppResult.Success(Unit)
            }
            if (sdkToken != null) storage.cacheToken(sdkToken)
            // SDK 대기 중 외부 세션 변경이나 OS 권한 변경이 일어날 수 있으므로 재확인한다.
            if (snapshot().revision != session.revision || !client.canDisplayNotifications()) {
                return@withLock AppResult.Success(Unit)
            }
            val result = register(session, token, storage.deviceId())
            if (result is AppResult.Success && snapshot().revision == session.revision) {
                registered = session.revision to token
            }
            // 캐시 등록으로 기존 연결을 복구해도 SDK에서 교체된 토큰을 확인해야 한다.
            if (sdkToken == null) retryableFailure() else result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // SDK/저장소 예외에 토큰이 포함될 수 있어 원문을 상위 오류나 로그에 복사하지 않는다.
            retryableFailure()
        }
    }

    /**
     * 로그아웃/계정 교체는 진행 중 등록 뒤에 직렬 실행된다. 폐기 의도를 먼저 디스크에
     * 기록하므로 중간에 프로세스가 종료되어도 폐기할 토큰을 신규 계정에 재등록하지 않는다.
     * 호출자 UI가 사라져도 자격정보 정리는 완료하며, 서버 실패는 로컬 로그아웃을 막지 않는다.
     */
    suspend fun changeSession(discard: suspend () -> Boolean, logoutOnServer: Boolean = true, change: suspend () -> Unit) = mutex.withLock {
        withContext(NonCancellable) {
            // 폐기 필요 여부도 잠금 안에서 읽어 동시에 완료된 두 로그인 간의 경쟁을 막는다.
            if (discard()) {
                storage.setPendingDeletion(true)
                if (logoutOnServer) try { logout(snapshot(), storage.cachedToken()) } catch (_: Exception) { /* 로컬 정리 우선 */ }
                registered = null
                client.clearNotifications()
                finishDeletion()
            }
            change()
        }
    }

    private suspend fun finishDeletion(): Boolean {
        if (!storage.pendingDeletion()) return true
        return try {
            client.deleteToken()
            storage.cacheToken(null)
            storage.setPendingDeletion(false)
            registered = null
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private fun retryableFailure() = AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
}
