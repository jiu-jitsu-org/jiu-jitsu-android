package kr.bjj_oss.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 푸시 · 공유 링크가 보던 상세를 다시 쌓지 않는 기준(#46). */
class SamePageTest {
    @Test fun queryAndTrailingSlashAreIgnored() {
        assertTrue(isSamePage("https://web.example.com/competition/5", "https://web.example.com/competition/5?utm_medium=share&utm_source=kakao"))
        assertTrue(isSamePage("https://web.example.com/community/12/?commentId=3", "https://WEB.example.com/community/12?utm_medium=share&commentId=3"))
    }

    @Test fun differentPageOrOriginIsNotSame() {
        assertFalse(isSamePage("https://web.example.com/competition/5", "https://web.example.com/competition/6"))
        assertFalse(isSamePage("https://web.example.com/community/12", "https://web.example.com/community/balance/12"))
        assertFalse(isSamePage("https://other.example.com/community/12", "https://web.example.com/community/12"))
        assertFalse(isSamePage(null, "https://web.example.com/community/12"))
        // 같은 글이라도 다른 댓글 위치로 가는 링크는 연다.
        assertFalse(isSamePage("https://web.example.com/community/12", "https://web.example.com/community/12?commentId=99"))
        assertFalse(isSamePage("not a url", "https://web.example.com/community/12"))
    }
}
