package kr.bjj_oss.data

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kr.bjj_oss.data.model.dto.request.UpdateNoticeSettingRequest
import kr.bjj_oss.data.model.dto.response.FetchNoticeSettingData
import kr.bjj_oss.data.model.dto.response.SettingsResponseAdapters
import kr.bjj_oss.data.model.dto.response.toInfo
import org.junit.Assert.*
import org.junit.Test

class NoticeSettingsWireTest {
    private val moshi = Moshi.Builder().add(SettingsResponseAdapters()).addLast(KotlinJsonAdapterFactory()).build()
    private val requests = moshi.adapter(UpdateNoticeSettingRequest::class.java)
    private val responses = moshi.adapter(FetchNoticeSettingData::class.java)

    @Test fun onlyUntouchedCompetitionIsOmitted() {
        val four = UpdateNoticeSettingRequest(false, true, true, false)
        val body = requests.toJsonValue(four) as Map<*, *>
        assertEquals(setOf("securityEnabled", "serviceEnabled", "communityEnabled", "marketingEnabled"), body.keys)
        assertEquals(false, body["securityEnabled"])
        assertEquals(false, (requests.toJsonValue(four.copy(competitionEnabled = false)) as Map<*, *>)["competitionEnabled"])
    }

    @Test fun nullableCompetitionCanDefaultInOlderResponses() {
        val fields = """{"security_enabled":false,"service_enabled":true,"community_enabled":true,"marketing_enabled":false}"""
        val result = requireNotNull(responses.fromJson(fields)).toInfo()
        assertFalse(result.securityEnabled)
        assertFalse(result.competitionEnabled)
        assertTrue(result.communityEnabled)
    }

    @Test fun onlyEditedBalanceResultTravels() {
        val four = UpdateNoticeSettingRequest(true, true, false, false)
        assertFalse((requests.toJsonValue(four) as Map<*, *>).containsKey("balanceResultEnabled"))
        val edited = requests.toJsonValue(four.copy(balanceResultEnabled = false)) as Map<*, *>
        assertEquals(false, edited["balanceResultEnabled"])
        assertEquals(false, edited["communityEnabled"])
    }

    @Test fun balanceResultDefaultsOnAndReadsBothKeyStyles() {
        val missing = """{"securityEnabled":true,"serviceEnabled":true,"communityEnabled":false,"marketingEnabled":false}"""
        val absent = requireNotNull(responses.fromJson(missing)).toInfo()
        assertTrue(absent.balanceResultEnabled)
        assertFalse(absent.communityEnabled)
        val camel = """{"securityEnabled":true,"serviceEnabled":true,"communityEnabled":true,"marketingEnabled":false,"balanceResultEnabled":false}"""
        assertFalse(requireNotNull(responses.fromJson(camel)).toInfo().balanceResultEnabled)
        val snake = """{"security_enabled":true,"service_enabled":true,"community_enabled":true,"marketing_enabled":false,"balance_result_enabled":false}"""
        val legacy = requireNotNull(responses.fromJson(snake)).toInfo()
        assertFalse(legacy.balanceResultEnabled)
        assertTrue(legacy.communityEnabled)
    }

    @Test(expected = JsonDataException::class) fun incompletePreferencesCannotBecomeEditable() {
        responses.fromJson("""{"securityEnabled":true,"serviceEnabled":false,"communityEnabled":true}""")
    }
}
