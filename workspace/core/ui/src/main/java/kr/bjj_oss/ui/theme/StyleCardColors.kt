package kr.bjj_oss.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kr.bjj_oss.model.BELT_RANK

@Immutable
data class BeltCardColors(val background: Color, val title: Color, val category: Color)

object StyleCardColors {
    val profileBackground = Color(0xFFEDEFEF)
    val back = Color(0xFF656565)
    val outline = Color(0xFFB2B2B2)
    val registerPressed = Color(0xFFC2E6FF)

    private val white = BeltCardColors(Color(0xFFE3E7EC), Color(0xFF4B535E), Color(0xFF5A626C))
    private val blue = BeltCardColors(Color(0xFFD3EBFF), Color(0xFF00396F), Color(0xFF2A5D8C))
    private val purple = BeltCardColors(Color(0xFFF3E0FF), Color(0xFF4A1866), Color(0xFF6C4085))
    private val brown = BeltCardColors(Color(0xFFF1E1D6), Color(0xFF3F2011), Color(0xFF634738))
    private val black = BeltCardColors(Color(0xFFD6D6D6), Color(0xFF111111), Color(0xFF383838))

    /** 앞면 배경, 이름, 분류 색을 같은 띠의 조합으로 반환한다. 미지정 벨트는 포즈와 동일하게 흰띠로 표시한다. */
    fun forBelt(belt: BELT_RANK?): BeltCardColors = when (belt) {
        is BELT_RANK.BLUE -> blue
        is BELT_RANK.PURPLE -> purple
        is BELT_RANK.BROWN -> brown
        is BELT_RANK.BLACK -> black
        is BELT_RANK.WHITE, null -> white
    }
}
