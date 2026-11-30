package kr.bjj_oss.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.api.common.toAppResult
import kr.bjj_oss.data.model.dto.response.PublicProfileData
import kr.bjj_oss.data.model.dto.response.toProfile
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.MedalCount
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class PublicProfileMappingTest {
    private val adapter = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build().adapter(PublicProfileData::class.java)

    @Test fun countsOnlyNamedPublicDivisionsAndKeepsUnknownBlockState() {
        val result = adapter.fromJson("""{"userId":27,"nickname":"author","isOwner":null,
            "competitions":[{"competitionName":"Open","divisions":[{"competitionRank":"GOLD"},{"competitionRank":"BRONZE"}]},
            {"competitionName":" ","divisions":[{"competitionRank":"SILVER"}]}]}""")!!.toProfile()
        assertEquals(27, result.userId)
        assertNull(result.isBlocked)
        assertFalse(result.profile.isOwner)
        assertEquals(2, result.profile.competitions?.size)
        assertEquals(MedalCount(1, 0, 1), result.profile.medalCount)
    }

    @Test fun distinguishesMissingMemberFromAnUnrelatedHttp404() = runBlocking {
        for (body in listOf("""{"code":"U0011"}""", "<html>Not found</html>")) {
            val result = safeApiCall {
                throw HttpException(Response.error<Unit>(404, body.toResponseBody()))
            }.toAppResult { Unit } as AppResult.Failure
            assertEquals(404, result.error.httpCode)
            assertEquals(if (body.startsWith("{")) "U0011" else null, result.error.serverCode)
        }
    }
}
