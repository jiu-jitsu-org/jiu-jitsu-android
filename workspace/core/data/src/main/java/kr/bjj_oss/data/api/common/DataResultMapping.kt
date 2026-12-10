package kr.bjj_oss.data.api.common

import java.io.InterruptedIOException
import kr.bjj_oss.data.model.dto.DtoCommonCode
import kr.bjj_oss.data.model.dto.response.ApiResponse
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult

/**
 * Converts a transport result into the stable result contract exposed by repositories.
 *
 * This is deliberately internal: Retrofit/Moshi failures are implementation details of
 * `core:data` and must not leak into feature or domain modules.
 */
internal inline fun <T, R> ApiResult<T>.toAppResult(
    transform: (T) -> R,
): AppResult<R> = when (this) {
    is ApiResult.Success -> AppResult.Success(transform(data))
    is ApiResult.Failure -> AppResult.Failure(error.toAppError())
}

/**
 * Validates the backend's envelope before mapping its nullable payload.
 *
 * Several endpoints return HTTP 200 even for business failures. Checking only the HTTP status
 * would therefore turn an error into a misleading empty success value.
 */
internal inline fun <T, R> ApiResult<ApiResponse<T>>.mapEnvelope(
    requireSuccessCode: Boolean = true,
    transform: (T) -> R,
): AppResult<R> = when (this) {
    is ApiResult.Failure -> AppResult.Failure(error.toAppError())
    is ApiResult.Success -> {
        val response = data
        val payload = response.data
        if (response.success == true && (!requireSuccessCode || response.code == DtoCommonCode.OK_CODE) && payload != null) {
            AppResult.Success(transform(payload))
        } else {
            AppResult.Failure(
                AppError(
                    kind = AppErrorKind.SERVER,
                    message = response.message,
                    serverCode = response.code,
                    retryable = false,
                ),
            )
        }
    }
}

/** Maps low-level failures while preserving the information useful for recovery and diagnostics. */
internal fun ApiError.toAppError(): AppError = when (this) {
    is ApiError.Network -> AppError(
        kind = AppErrorKind.NETWORK,
        message = cause.message,
        retryable = true,
        // OkHttp의 연결 · 읽기(SocketTimeoutException)와 호출 전체 시간 초과는 모두 InterruptedIOException이다.
        timedOut = cause is InterruptedIOException,
    )

    is ApiError.Http -> AppError(
        kind = AppErrorKind.HTTP,
        message = body?.message ?: body?.error ?: message,
        httpCode = code,
        serverCode = body?.code,
        accountSuspension = if (body?.code == "U0017") {
            val until = (body.data as? Map<*, *>)?.get("suspendedUntil") as? String
            kr.bjj_oss.model.AccountSuspension(kr.bjj_oss.model.ServerDateTimeParser.parse(until))
        } else null,
        retryable = code in 500..599,
        timedOut = code == HTTP_REQUEST_TIMEOUT,
    )

    is ApiError.Server -> AppError(
        kind = AppErrorKind.SERVER,
        message = message,
        serverCode = code,
    )

    is ApiError.Serialization -> AppError(
        kind = AppErrorKind.SERIALIZATION,
        message = cause.message,
    )

    is ApiError.Unknown -> AppError(
        kind = AppErrorKind.UNKNOWN,
        message = cause.message,
        retryable = true,
    )
}

/** 서버가 요청을 기다리다 끊은 응답(408). 소켓 시간 초과와 같은 timedOut으로 본다. */
internal const val HTTP_REQUEST_TIMEOUT = 408
