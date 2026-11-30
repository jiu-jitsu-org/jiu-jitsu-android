package kr.bjj_oss.data.api.common

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import retrofit2.HttpException
import kotlin.coroutines.cancellation.CancellationException

@PublishedApi
internal val serverErrorAdapter = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build().adapter(ServerError::class.java)

suspend inline fun <T> safeApiCall(
    crossinline block: suspend () -> T
): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: HttpException) {
    val error = e.response()?.errorBody()?.use { body ->
        try {
            serverErrorAdapter.fromJson(body.source())
        } catch (_: IOException) {
            null
        } catch (_: JsonDataException) {
            null
        }
    }
    ApiResult.Failure(ApiError.Http(e.code(), e.message(), error))
} catch (e: java.io.IOException) {
    ApiResult.Failure(ApiError.Network(e))
} catch (e: JsonDataException) {
    ApiResult.Failure(ApiError.Serialization(e))
} catch (e: ServerApiException) {
    ApiResult.Failure(ApiError.Server(e.code, e.message))
} catch (t: Throwable) {
    // 코루틴 취소는 그대로 전파
    if (t is CancellationException) throw t
    ApiResult.Failure(ApiError.Unknown(t))
}
