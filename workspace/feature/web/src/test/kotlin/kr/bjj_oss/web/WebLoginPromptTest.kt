package kr.bjj_oss.web

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test

/** 로그인 안내 제목이 iOS(AppTabFeature+LoginPrompt.swift)와 같은지 이유마다 확인한다. */
class WebLoginPromptTest {

    private val strings: Map<String, String> by lazy {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    private fun titleText(reason: String?): String {
        val id = loginPromptTitle(reason)
        val name = R.string::class.java.fields.single { it.getInt(null) == id }.name
        // 리소스의 \n은 화면에서 줄바꿈이 된다.
        return strings.getValue(name).replace("\\n", "\n")
    }

    @Test
    fun `이유마다 iOS 제목이 뜬다`() {
        val expected = mapOf(
            "like" to "로그인하고 좋아요를 눌러 보세요",
            "save" to "로그인하고 글을 저장해 보세요",
            "write" to "로그인하고 첫 글을 써 보세요",
            "comment" to "로그인하고 댓글을 남겨 보세요",
            "reply" to "로그인하고 답글을 남겨 보세요",
            "vote" to "로그인하고 투표해 보세요",
            "interest" to "로그인하면 마감 전날 알려 드려요",
            "alert" to "로그인하고 알림을 받아 보세요",
            "interest_filter" to "로그인하고 관심 대회만 보세요",
            "info_report" to "로그인하고 정보를 알려 주세요",
            "record" to "로그인하고 기록을 남겨 보세요",
            "report" to "로그인하고 신고해 주세요",
            "block" to "로그인하면 차단할 수 있어요",
            "profile" to "로그인하고 프로필을 보세요",
        )
        expected.forEach { (reason, title) -> assertEquals(reason, title, titleText(reason)) }
    }

    @Test
    fun `만료 · MY 탭 · 이유 없음 · 모르는 값은 기본 제목`() {
        listOf("session_expired", "my_tab", null, "", "unknown").forEach { reason ->
            assertEquals(reason.toString(), "로그인하고 더 많은\n기능을 이용해 보세요", titleText(reason))
        }
    }

    @Test
    fun `웹이 보내는 이유는 모두 제목이 정해져 있다`() {
        // 웹이 보내는 이유 목록(LOGIN_REASONS)에 새 값이 생기면 제목을 정하라고 알린다.
        val defaults = setOf("session_expired", "my_tab")
        LOGIN_REASONS.filterNot { it in defaults }.forEach { reason ->
            assert(loginPromptTitle(reason) != R.string.web_login_title_default) { "$reason 제목 없음" }
        }
    }

    @Test
    fun `본문과 닫기 버튼은 iOS와 같다`() {
        assertEquals("커뮤니티 참여와 프로필 설정이 가능해요.", strings.getValue("web_login_message"))
        assertEquals("닫기", strings.getValue("web_close"))
    }
}
