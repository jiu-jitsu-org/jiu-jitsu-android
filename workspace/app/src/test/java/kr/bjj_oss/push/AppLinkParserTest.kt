package kr.bjj_oss.push

import kr.bjj_oss.ui.components.DockTab
import org.junit.Assert.*
import org.junit.Test

/** 공유 링크 · 앱 주소 규칙(#26, iOS DeepLink와 같음). */
class AppLinkParserTest {
    private val parser = AppLinkParser("https://web.example.com", false)
    private fun app(url: String) = "bjjossapp://open?url=" + java.net.URLEncoder.encode(url, "UTF-8").replace("+", "%20")

    @Test fun detailLinksOpenWithQueryKept() {
        assertEquals(AppLink("/community/12", null), parser.parse("https://web.example.com/community/12"))
        assertEquals("/community/balance/34", parser.parse("https://WEB.example.com/community/balance/34")?.path)
        assertEquals("/competition/56", parser.parse("https://web.example.com:443/competition/56/")?.path)
        val shared = parser.parse("https://web.example.com/community/12?commentId=7&utm_medium=share&utm_source=kakao#c7")
        assertEquals(AppLink("/community/12?commentId=7&utm_medium=share&utm_source=kakao", "share"), shared)
    }

    @Test fun appAddressUnwrapsInnerHttpsOnce() {
        val inner = "https://web.example.com/community/12?commentId=7&utm_medium=share&q=a+b"
        assertEquals(AppLink("/community/12?commentId=7&utm_medium=share&q=a+b", "share", viaAppScheme = true), parser.parse(app(inner)))
        assertEquals(false, parser.parse(inner)?.viaAppScheme)
        assertEquals("/competition/9", parser.parse(app("https://web.example.com/competition/9"))?.path)
        // 인코딩하지 않은 주소는 첫 & 앞까지만 실린다(iOS와 같음).
        assertEquals("/community/12?a=1", parser.parse("bjjossapp://open?url=https://web.example.com/community/12?a=1&b=2")?.path)
    }

    @Test fun otherPathsHostsAndSchemesAreIgnored() {
        listOf(
            null, "", "https://web.example.com/", "https://web.example.com/community/write",
            "https://web.example.com/community/search", "https://web.example.com/competition",
            "https://web.example.com/community/0", "https://web.example.com/community/012",
            "https://web.example.com/community/1abc", "https://web.example.com/community/%31",
            "https://web.example.com/community/12/edit", "https://web.example.com/community/balance/",
            "https://web.example.com//community/12", "http://web.example.com/community/12",
            "https://evil.example.com/community/12", "https://web.example.com.evil.test/community/12",
            "https://user@web.example.com/community/12", "https://web.example.com:8443/community/12",
            "intent://web.example.com/community/12", "kakaoabc://oauth?code=1",
        ).forEach { assertNull(it, parser.parse(it)) }
    }

    @Test fun malformedOrNestedAppAddressIsIgnored() {
        listOf(
            "bjjossapp://open", "bjjossapp://open?url=", "bjjossapp://open?link=" + app("https://web.example.com/community/12"),
            app("bjjossapp://open?url=https%3A%2F%2Fweb.example.com%2Fcommunity%2F12"),
            app("http://web.example.com/community/12"), app("https://evil.example.com/community/12"),
            "bjjossapp://open?url=%E0%A4%A", app("https://web.example.com/community/write"),
            "bjjossapp://other?url=https%3A%2F%2Fweb.example.com%2Fcommunity%2F12",
        ).forEach { assertNull(it, parser.parse(it)) }
    }

    @Test fun invalidEnvironmentNeverOpens() {
        assertNull(AppLinkParser("", false).parse("https://web.example.com/community/12"))
        assertNull(AppLinkParser("http://localhost:3000", true).parse("http://localhost:3000/community/12"))
    }

    @Test fun competitionOpensInCompetitionTab() {
        assertEquals(DockTab.Competition, pendingTab("id|/competition/5"))
        assertEquals(DockTab.Competition, pendingTab("id|/competition/5?utm_medium=share"))
        assertEquals(DockTab.Home, pendingTab("id|/community/5"))
        assertEquals(DockTab.Home, pendingTab("id|/community/balance/5"))
        assertEquals(DockTab.Home, pendingTab("/competition/5"))
    }
}
