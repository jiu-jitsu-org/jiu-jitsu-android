package kr.bjj_oss.profile.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Weight digits as shown and prefilled, e.g. "76" or "82.5" (iOS `CompetitionWeightLimit.kgText`,
 * whose number format rounds half to even).
 */
internal fun competitionWeightText(kg: Double): String =
    BigDecimal(kg.toString()).setScale(1, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()

/** "2026 서울 오픈"; registered names often contain the year already, so it is prepended only when missing. */
internal fun competitionTitle(name: String, year: Int?): String {
    val text = year?.toString() ?: return name
    return if (name.contains(text)) name else "$text $name"
}

/**
 * Division words: uniform and weight are joined by a space ("도복 -76kg"), and a belt is set apart
 * with " · " ("퍼플 · 노기 -76kg"). Null when nothing was entered.
 */
internal fun joinDivision(belt: String?, uniform: String?, weight: String?): String? {
    val division = listOfNotNull(uniform, weight).joinToString(" ").ifEmpty { null }
    return listOfNotNull(belt, division).joinToString(" · ").ifEmpty { null }
}

/**
 * Trims pasted or typed weight to digits with at most three integer digits and one decimal digit
 * instead of rejecting it (iOS `sanitizedWeightText`): a comma is a decimal point and a leading
 * point reads as "0.", so ".5" stays a half rather than becoming 5.
 */
internal fun sanitizeWeightInput(text: String): String {
    val integer = StringBuilder()
    var fraction: StringBuilder? = null
    for (character in text.replace(',', '.')) {
        if (character == '.') {
            if (fraction == null) {
                if (integer.isEmpty()) integer.append('0')
                fraction = StringBuilder()
            }
        } else if (character in '0'..'9') {
            val digits = fraction
            if (digits != null) {
                if (digits.isEmpty()) digits.append(character)
            } else if (integer.length < 3) integer.append(character)
        }
    }
    return if (fraction == null) integer.toString() else "$integer.$fraction"
}
