package kr.bjj_oss.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import android.widget.Toast
import kr.bjj_oss.model.AccountSuspension
import kr.bjj_oss.model.ServerDateTimeParser
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Suppress("DEPRECATION") // Foreground custom toast allows the complete notice to wrap beyond two lines.
fun Context.showProfileSuspensionToast(suspension: AccountSuspension) {
    val date = suspension.until?.atZone(ServerDateTimeParser.seoul)
    val notice = if (date == null) getString(R.string.profile_change_suspended) else {
        val pattern = if (date.minute == 0) "M월 d일 a h시" else "M월 d일 a h시 m분"
        val time = date.format(DateTimeFormatter.ofPattern(pattern, Locale.KOREAN))
        getString(R.string.profile_change_suspended_until, time)
    }
    val inset = (16 * resources.displayMetrics.density).roundToInt()
    val label = TextView(this).apply {
        text = notice.split(' ').joinToString(" ") { it.toCharArray().joinToString("\u2060") }
        contentDescription = notice
        setTextColor(Color.WHITE)
        textSize = 15f
        maxWidth = resources.displayMetrics.widthPixels - inset * 2
        setPadding(inset, inset, inset, inset)
        background = GradientDrawable().apply {
            setColor(Color.DKGRAY)
            cornerRadius = inset.toFloat()
        }
    }
    Toast(applicationContext).apply {
        duration = Toast.LENGTH_LONG
        view = label
    }.show()
}
