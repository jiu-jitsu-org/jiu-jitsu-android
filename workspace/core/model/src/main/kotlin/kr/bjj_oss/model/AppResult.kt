package kr.bjj_oss.model

/**
 * Stable result contract exposed by repositories and reusable operations.
 *
 * Transport-specific exceptions are converted to this type inside the data layer. Keeping the
 * result free of Retrofit, Moshi, and Android classes lets ViewModels and domain code react to
 * failures without learning how the data was fetched.
 */
sealed interface AppResult<out T> {

    /** A completed operation whose value is safe to expose outside the data layer. */
    data class Success<T>(val data: T) : AppResult<T>

    /** A failed operation represented by an app-level error rather than a transport exception. */
    data class Failure(val error: AppError) : AppResult<Nothing>
}

/**
 * Error information that is meaningful across data, domain, and presentation boundaries.
 *
 * [message] may contain a backend-provided explanation, but it is not guaranteed to be suitable
 * for direct display. The presentation layer decides the final localized message from [kind].
 */
data class AppError(
    val kind: AppErrorKind,
    val message: String? = null,
    val httpCode: Int? = null,
    val serverCode: String? = null,
    val retryable: Boolean = false,
    val accountSuspension: AccountSuspension? = null,
    // 갱신 계층이 재인증이 필요하다고 확정한 경우에만 설정한다.
    val sessionExpired: Boolean = false,
    // 응답을 기다리다 시간이 지나 끊긴 실패(소켓 · 호출 시간 초과, HTTP 408). 세션 복원 기록의 timeout.
    // 판단은 core:data가 한다 — 위 계층은 HTTP 코드를 따로 해석하지 않는다.
    val timedOut: Boolean = false,
    val hostLookupFailed: Boolean = false,
)

data class AccountSuspension(val until: java.time.Instant?)

/** Coarse categories used by presentation code to choose user-facing recovery behavior. */
enum class AppErrorKind {
    NETWORK,
    HTTP,
    SERVER,
    SERIALIZATION,
    UNKNOWN,
}
