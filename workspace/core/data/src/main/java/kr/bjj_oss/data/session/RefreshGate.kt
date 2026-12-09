package kr.bjj_oss.data.session

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared by REST and every WebView. The store commits only if the account revision still matches. */
internal class RefreshGate(
    private val snapshot: suspend () -> TokenSnapshot,
    private val fetch: suspend (String) -> AppResult<Pair<String, String>>,
    private val commit: suspend (TokenSnapshot, String, String) -> Boolean,
    private val elapsedMillis: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class RecentRefresh(val access: String, val revision: Long, val completedAt: Long)
    private var recent: RecentRefresh? = null
    private val lock = Mutex()
    @Volatile private var completion = 0L
    private var lastResult: AppResult<String>? = null
    private var lastRevision = -1L
    private var lastToken: String? = null

    suspend fun refresh(
        expiredToken: String?,
        expectedRevision: Long? = null,
        reusableWebToken: ((String) -> Boolean)? = null,
    ): AppResult<String> {
        val enteredAt = completion
        return lock.withLock {
            val before = snapshot()
            if (expectedRevision != null && before.revision != expectedRevision) return@withLock expired()
            val access = before.accessToken
            if (access.isNullOrBlank()) return@withLock expired()
            if (access != expiredToken) return@withLock AppResult.Success(access)
            if (completion > enteredAt && lastRevision == before.revision && lastToken == access) {
                lastResult?.let { return@withLock it }
            }
            val previous = recent
            if (reusableWebToken != null && previous != null && previous.revision == before.revision &&
                previous.access == access && elapsedMillis() - previous.completedAt < 30_000 && reusableWebToken(access)
            ) return@withLock AppResult.Success(access)
            val refresh = before.refreshToken?.takeIf { it.isNotBlank() }
                ?: return@withLock AppResult.Failure(AppError(AppErrorKind.SERVER, sessionExpired = true))
            // 서버가 일회용 refresh 토큰을 회전한 뒤 화면이 사라져도 새 토큰 쌍의 저장까지 마친다.
            withContext(NonCancellable) {
                val outcome = when (val result = fetch(refresh)) {
                    is AppResult.Failure -> result
                    is AppResult.Success -> {
                        val (newAccess, newRefresh) = result.data
                        if (newAccess.isBlank() || newRefresh.isBlank() || !commit(before, newAccess, newRefresh)) expired()
                        else {
                            recent = RecentRefresh(newAccess, before.revision, elapsedMillis())
                            AppResult.Success(newAccess)
                        }
                    }
                }
                lastResult = outcome
                lastRevision = before.revision
                lastToken = access
                completion++
                outcome
            }
        }
    }
    private fun expired() = AppResult.Failure(AppError(AppErrorKind.SERVER))
}
