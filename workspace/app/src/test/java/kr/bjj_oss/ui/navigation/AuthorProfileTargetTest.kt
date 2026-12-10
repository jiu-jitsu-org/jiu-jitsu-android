package kr.bjj_oss.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** 웹에서 작성자를 눌렀을 때 어느 화면으로 갈지(iOS AppTabFeature 기준). */
class AuthorProfileTargetTest {
    @Test fun myselfStacksMyOnlyOnHomeTab() {
        assertEquals(AuthorProfileTarget.PushMy, authorProfileTarget(AuthorProfileSource.Home, isMe = true))
    }

    @Test fun myselfFromCompetitionTabSwitchesToMyTab() {
        assertEquals(AuthorProfileTarget.MyTab, authorProfileTarget(AuthorProfileSource.Competition, isMe = true))
    }

    @Test fun myselfFromMySubviewReturnsToMyTab() {
        assertEquals(AuthorProfileTarget.MyTab, authorProfileTarget(AuthorProfileSource.MySubview, isMe = true))
    }

    @Test fun otherMemberOpensPublicProfileFromEverySource() {
        AuthorProfileSource.entries.forEach {
            assertEquals(AuthorProfileTarget.Public, authorProfileTarget(it, isMe = false))
        }
    }
}
