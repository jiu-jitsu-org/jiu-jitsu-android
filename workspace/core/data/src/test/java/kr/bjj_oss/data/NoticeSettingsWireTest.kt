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

    @Test fun untouchedOptionalSettingsAreOmitted() {
        val four = UpdateNoticeSettingRequest(false, true, true, false)
        val body = requests.toJsonValue(four) as Map<*, *>
        assertEquals(setOf("securityEnabled", "serviceEnabled", "communityEnabled", "marketingEnabled"), body.keys)
        assertEquals(false, body["securityEnabled"])
        val balanceOnly = requests.toJsonValue(four.copy(balanceResultEnabled = false)) as Map<*, *>
        assertEquals(false, balanceOnly["balanceResultEnabled"])
        assertFalse(balanceOnly.containsKey("competitionEnabled"))
        assertEquals(false, (requests.toJsonValue(four.copy(competitionEnabled = false)) as Map<*, *>)["competitionEnabled"])
    }

    @Test fun missingOptionalFieldsUseTheirServerDefaults() {
        val fields = """{"security_enabled":false,"service_enabled":true,"community_enabled":true,"marketing_enabled":false}"""
        val result = requireNotNull(responses.fromJson(fields)).toInfo()
        assertFalse(result.securityEnabled)
        assertFalse(result.competitionEnabled)
        assertTrue(result.communityEnabled)
        assertTrue(result.balanceResultEnabled)
    }

    @Test fun balanceResultCanBeDisabledIndependentlyInBothResponseFormats() {
        for (key in listOf("balanceResultEnabled", "balance_result_enabled")) {
            val json = """{"securityEnabled":true,"serviceEnabled":true,"communityEnabled":true,"marketingEnabled":false,"$key":false}"""
            val result = requireNotNull(responses.fromJson(json)).toInfo()
            assertTrue(result.communityEnabled)
            assertFalse(result.balanceResultEnabled)
        }
    }

    @Test(expected = JsonDataException::class) fun incompletePreferencesCannotBecomeEditable() {
        responses.fromJson("""{"securityEnabled":true,"serviceEnabled":false,"communityEnabled":true}""")
    }
}
