package kr.bjj_oss.webview

import org.junit.Assert.*
import org.junit.Test

/** 확장한 상세 경로도 기존 동일 origin·숫자 ID 경계를 유지하는지 검증한다. */
class PushDetailPolicyTest {
    private val policy = WebUrlPolicy("https://web.example.com")
    @Test fun balanceDetailsAndCompetitionScreensAreTrusted() {
        listOf("/community/balance/12", "/competition", "/competition/34").forEach {
            assertEquals("https://web.example.com$it", policy.resolveScreenPath(it))
        }
    }
    @Test fun newRoutesRejectInvalidPathsAndExternalOrigins() {
        listOf("/competition/", "/competition/0", "/competition/01", "/competition/1/edit",
            "/community/balance", "/community/balance/%31", "/community/balance/1/../write",
            "//evil.test/competition/1").forEach { assertNull(it, policy.resolveScreenPath(it)) }
        assertFalse(policy.isTrustedDocument("https://evil.test/competition/1"))
        assertFalse(policy.isTrustedDocument("https://web.example.com:444/competition/1"))
    }
}
