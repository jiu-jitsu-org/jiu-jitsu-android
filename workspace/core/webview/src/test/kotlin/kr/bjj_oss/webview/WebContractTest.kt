package kr.bjj_oss.webview

import org.junit.Assert.*
import org.junit.Test

class WebContractTest {
    @Test fun rejectsMalformedAnalyticsParameters() {
        for (params in listOf("[]", "null", """{"surface":"native"}""", """{"page":9007199254740992}""", """{"ga_value":1}""")) {
            assertNull(params, BridgeCodec.decode("""{"type":"ANALYTICS_EVENT","payload":{"name":"list_load_more","params":$params}}"""))
        }
        assertNotNull(BridgeCodec.decode("""{"type":"ANALYTICS_EVENT","payload":{"name":"list_load_more","params":{"page":9007199254740991}}}"""))
    }

    @Test fun analyticsAcceptsQuotedEnvelopeAndEnforcesSearchContract() {
        val search = """{"type":"ANALYTICS_EVENT","payload":{"name":"search","params":{"result_bucket":"1-5","from":"community_search"}}}"""
        val expected = WebMessage.Analytics("search", mapOf("result_bucket" to "1-5", "from" to "community_search"), emptyMap())
        assertEquals(expected, BridgeCodec.decode(search))
        assertEquals(expected, BridgeCodec.decode(kotlinx.serialization.json.JsonPrimitive(search).toString()))
        assertNull(BridgeCodec.decode(search.replace("result_bucket", "search_term")))
        assertNull(BridgeCodec.decode(search.replace("community_search", "x".repeat(101))))
        for (invalid in listOf("true", "1.5", "{}", "[]", "-9007199254740992")) {
            assertNull(BridgeCodec.decode("""{"type":"ANALYTICS_EVENT","payload":{"name":"list_load_more","params":{"page":$invalid}}}"""))
        }
    }

    @Test fun openUserProfileDecodesBothFields() {
        assertEquals(WebMessage.OpenUserProfile(5, false),
            BridgeCodec.decode("""{"type":"OPEN_USER_PROFILE","payload":{"userId":5,"isMe":false}}"""))
        assertEquals(WebMessage.OpenUserProfile(17, true),
            BridgeCodec.decode("""{"type":"OPEN_USER_PROFILE","payload":{"userId":17,"isMe":true}}"""))
    }

    @Test fun openUserProfileRequiresIntegerIdAndBooleanIsMe() {
        listOf(
            """{"userId":5}""", """{"isMe":false}""",
            """{"userId":"5","isMe":false}""", """{"userId":5,"isMe":"false"}""",
        ).forEach { payload ->
            assertNull(payload, BridgeCodec.decode("""{"type":"OPEN_USER_PROFILE","payload":$payload}"""))
        }
    }

    @Test fun profileChangesUseTheWebContractWithoutAnOpenAcknowledgement() {
        assertEquals("""{"type":"PROFILE_UPDATED"}""", NativeMessage.profileUpdated.json())
        assertEquals("""{"type":"USER_BLOCK_CHANGED","payload":{"userId":17,"blocked":false}}""",
            NativeMessage.userBlockChanged(17, false).json())
    }

    @Test fun sheetOpenAcceptsOnlyJsonBooleanAndDefaultsClosed() {
        assertEquals(WebMessage.SheetOpen(true), BridgeCodec.decode("""{"type":"SET_SHEET_OPEN","payload":{"open":true}}"""))
        listOf("false", "null", "1", "\"true\"", "{}", "[]").forEach { value ->
            assertEquals(WebMessage.SheetOpen(false), BridgeCodec.decode("""{"type":"SET_SHEET_OPEN","payload":{"open":$value}}"""))
        }
        assertEquals(WebMessage.SheetOpen(false), BridgeCodec.decode("""{"type":"SET_SHEET_OPEN"}"""))
    }
    private val policy = WebUrlPolicy("https://web.example.com:443/")
    @Test fun trustedRoutesAndNormalizedPort() {
        listOf("/", "/community/3", "/community/write", "/community/3?sort=oldest", "/policies/privacy-policy", "/version-info?osName=ANDROID").forEach {
            assertTrue(it, policy.isTrustedDocument("https://web.example.com$it"))
        }
        assertEquals("https://web.example.com", policy.origin)
    }
    @Test fun rejectsOriginConfusionAndUnsupportedRoutes() {
        listOf(
            "https://web.example.com.evil.test/", "https://web.example.com@evil.test/", "https://evil.test@web.example.com/",
            "http://web.example.com/", "https://web.example.com:444/", "javascript:alert(1)", "file:///etc/passwd",
            "content://images/1", "intent://open", "//web.example.com/", "https://web.example.com/api/health",
            "https://web.example.com/community", "https://web.example.com/community/0", "https://web.example.com/community/3/edit",
            "https://web.example.com/community/%33", "https://web.example.com/policies/../api/auth/session",
        ).forEach { assertFalse(it, policy.isTrustedDocument(it)) }
    }
    @Test fun nativeSubviewPathsResolveOnlyAllowedSameOriginScreens() {
        listOf("/community/notifications", "/community/search", "/community/me").forEach { path ->
            val url = "https://web.example.com$path"
            assertEquals(url, policy.resolveScreenPath(path))
            // 자식 화면의 동일 URL 탐색도 기존 문서 정책을 통과한다.
            assertTrue(policy.isTrustedDocument(url))
        }
        assertEquals("https://web.example.com/community/me?tab=posts",
            policy.resolveScreenPath("/community/me?tab=posts"))
        listOf(null, "", " ", "community/me", "//evil.test/community/me",
            "https://web.example.com/community/me", "https://evil.test/community/me",
            "/api/health", "/community/me/edit", "/community/notification",
            "/community/%6De", "/community/me/../write", "/community/me\\edit",
            "/community/me with spaces").forEach { assertNull(it, policy.resolveScreenPath(it)) }
        assertFalse(policy.isTrustedDocument("https://evil.test/community/me"))
        assertFalse(policy.isTrustedDocument("https://web.example.com:444/community/notification"))
        assertEquals("http://localhost:3000/community/me",
            WebUrlPolicy("http://localhost:3000", true).resolveScreenPath("/community/me"))
    }
    @Test fun localhostHttpRequiresDebug() {
        assertTrue(WebUrlPolicy("http://localhost:3000", true).isTrustedDocument("http://localhost:3000/"))
        assertTrue(runCatching { WebUrlPolicy("http://localhost:3000") }.isFailure)
        assertTrue(runCatching { WebUrlPolicy("http://example.com", true) }.isFailure)
        assertTrue(runCatching { WebUrlPolicy("https://example.com/api") }.isFailure)
    }
    @Test fun allElevenInboundContractsDecode() {
        val messages = listOf(
            """{"type":"WEBVIEW_READY"}""", """{"type":"AUTH_LOGIN_PROMPT"}""",
            """{"type":"AUTH_LOGIN_MODAL","payload":{"reason":"write"}}""", """{"type":"AUTH_LOGOUT_REQUEST"}""",
            """{"type":"AUTH_TOKEN_REFRESH_REQUEST"}""", """{"type":"CLOSE_SUBVIEW"}""",
            """{"type":"OPEN_SUBVIEW","payload":{"url":"https://web.example.com/community/3"}}""",
            """{"type":"BACK_GUARD","payload":{"enabled":true}}""",
            """{"type":"SHOW_CONFIRM_DIALOG","payload":{"requestId":"same","title":"취소","confirmText":"나가기"}}""",
            """{"type":"SHOW_SELECT_SHEET","payload":{"requestId":"same","title":"신고","submitText":"보내기","options":[{"value":"OTHER","label":"기타","allowsCustomText":true}]}}""",
            """{"type":"SHOW_SHARE_SHEET","payload":{"url":"https://web.example.com/community/3"}}""",
        )
        messages.forEach { assertNotNull(it, BridgeCodec.decode(it)) }
    }
    @Test fun strictTypesAndMalformedInput() {
        listOf("{", "[]", """{"type":1}""", """{"type":"UNKNOWN"}""",
            """{"type":"BACK_GUARD","payload":{"enabled":"true"}}""",
            """{"type":"OPEN_SUBVIEW","payload":{"url":3}}""",
        ).forEach { assertNull(it, BridgeCodec.decode(it)) }
        assertNull(BridgeCodec.decode("""{"type":"SHOW_CONFIRM_DIALOG","payload":{"requestId":"1","title":2,"confirmText":"ok"}}"""))
        assertTrue(BridgeCodec.decode("""{"type":"SHOW_SELECT_SHEET","payload":{"requestId":"1","title":"x","submitText":"ok","options":[]}}""") is WebMessage.Select)
    }
    @Test fun repliesEscapeScriptInputAndKeepRequestIdInsidePayload() {
        val text = "quote'\"\\\n\u2028</script>"
        val msg = NativeMessage.select("id", "OTHER", text)
        val script = BridgeCodec.script(policy.origin, "doc:1", msg)
        assertTrue(script.contains("location.origin"))
        assertTrue(script.contains("__ossNativeDocument"))
        assertFalse(script.contains("\u2028"))
        assertTrue(msg.json().contains("\"payload\":{\"requestId\""))
        assertEquals("AUTH_LOGIN_SUCCESS", NativeMessage.login("FAKE_ONLY").toString())
        assertFalse(NativeMessage.login("FAKE_ONLY").toString().contains("FAKE_ONLY"))
    }
    @Test fun readyQueueGenerationAndGuardAreIndependent() {
        val a = WebDocument("a"); val b = WebDocument("b")
        a.start(); b.start()
        a.backGuard = true
        assertFalse(a.enqueue(a.generation, NativeMessage.login("FAKE_ONLY")))
        assertTrue(a.drain().isEmpty())
        assertTrue(a.claim("confirm-1")); assertFalse(a.claim("confirm-1")); assertTrue(b.claim("confirm-1"))
        assertTrue(a.markReady()); assertFalse(a.markReady())
        assertEquals(1, a.drain().size)
        assertTrue(a.backGuard)
        val old = a.generation
        a.start()
        assertFalse(a.backGuard); assertFalse(a.ready)
        assertFalse(a.enqueue(old, NativeMessage.cancelled))
        assertTrue(a.claim("confirm-1"))
        a.destroy(); assertFalse(a.matches(a.generation)); assertFalse(a.markReady())
    }
    @Test fun logoutReplacesQueuedLogin() {
        val doc = WebDocument("test"); doc.start()
        doc.enqueue(doc.generation, NativeMessage.login("FAKE_ONLY"))
        doc.enqueue(doc.generation, NativeMessage.logout)
        doc.markReady()
        assertEquals(listOf("AUTH_LOGOUT"), doc.drain().map { it.type })
    }
}
