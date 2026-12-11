package kr.bjj_oss.data.session

import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind

internal fun IOException.webSessionError() = AppError(
    kind = if (this is SSLException) AppErrorKind.UNKNOWN else AppErrorKind.NETWORK,
    retryable = true,
    timedOut = this is InterruptedIOException,
    hostLookupFailed = this is UnknownHostException,
)
