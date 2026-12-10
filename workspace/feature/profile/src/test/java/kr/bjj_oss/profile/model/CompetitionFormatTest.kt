package kr.bjj_oss.profile.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompetitionFormatTest {
    @Test fun weightTextDropsZeroFractionAndKeepsOneDecimal() {
        assertEquals("76", competitionWeightText(76.0))
        assertEquals("82.5", competitionWeightText(82.5))
        assertEquals("100", competitionWeightText(100.0))
        assertEquals("70", competitionWeightText(70.0))
        assertEquals("82.2", competitionWeightText(82.25))
        assertEquals("82.4", competitionWeightText(82.35))
    }

    @Test fun weightInputKeepsDigitsWithinThreeIntegerAndOneDecimal() {
        assertEquals("76", sanitizeWeightInput("76kg"))
        assertEquals("76", sanitizeWeightInput("-76"))
        assertEquals("76.5", sanitizeWeightInput("76.55"))
        assertEquals("0.5", sanitizeWeightInput(".5"))
        assertEquals("7.5", sanitizeWeightInput("7,5"))
        assertEquals("123", sanitizeWeightInput("1234"))
        assertEquals("76.5", sanitizeWeightInput("76..5"))
        assertEquals("76.", sanitizeWeightInput("76."))
        assertEquals("", sanitizeWeightInput(""))
        assertEquals("", sanitizeWeightInput("kg"))
    }

    @Test fun titlePrependsYearOnlyWhenNameLacksIt() {
        assertEquals("2026 서울 오픈", competitionTitle("서울 오픈", 2026))
        assertEquals("2026 서울 오픈", competitionTitle("2026 서울 오픈", 2026))
        assertEquals("서울 오픈 2026", competitionTitle("서울 오픈 2026", 2026))
        assertEquals("서울 오픈", competitionTitle("서울 오픈", null))
    }

    @Test fun divisionJoinsUniformAndWeightWithSpaceAndBeltWithDot() {
        assertEquals("도복 -76kg", joinDivision(null, "도복", "-76kg"))
        assertEquals("퍼플 · 노기 -76kg", joinDivision("퍼플", "노기", "-76kg"))
        assertEquals("노기 앱솔루트", joinDivision(null, "노기", "앱솔루트"))
        assertEquals("퍼플", joinDivision("퍼플", null, null))
        assertEquals("-76kg", joinDivision(null, null, "-76kg"))
        assertNull(joinDivision(null, null, null))
    }
}
