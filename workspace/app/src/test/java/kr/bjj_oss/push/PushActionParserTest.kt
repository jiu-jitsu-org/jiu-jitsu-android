package kr.bjj_oss.push

import org.junit.Assert.*
import org.junit.Test

/** 실제 Firebase 자격정보/서버 없이 입력 경계와 목적지 계약을 검증한다. */
class PushActionParserTest {
    private val parser = PushActionParser("https://web.example.com", false)

    @Test fun supportedActionsUseOnlyTheirContentPaths() {
        assertEquals("/community/12", parser.path("BOARD_DETAIL", "12"))
        assertEquals("/community/balance/34", parser.path("balance_detail", "34"))
        assertEquals("/competition/56", parser.path("COMPETITION_DETAIL", "56"))
    }

    @Test fun unknownOrMalformedPayloadDoesNotNavigate() {
        listOf(null, "", "0", "01", "-1", " 12", "12 ", "１２", "١٢", "%31", "1/2", "1?x=2", "1#x", "https://evil.test").forEach {
            assertNull(it, parser.path("BOARD_DETAIL", it))
        }
        listOf(null, "", "UNKNOWN", " BOARD_DETAIL", "BOARD_DETAIL ").forEach {
            assertNull(it, parser.path(it, "12"))
        }
    }

    @Test fun invalidEnvironmentNeverProducesDestination() {
        assertNull(PushActionParser("", false).path("BOARD_DETAIL", "12"))
        assertNull(PushActionParser("http://web.example.com", false).path("BOARD_DETAIL", "12"))
        assertEquals("/community/12", PushActionParser("http://localhost:3000", true).path("BOARD_DETAIL", "12"))
    }
}
