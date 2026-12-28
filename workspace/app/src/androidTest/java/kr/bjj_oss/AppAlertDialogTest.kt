package kr.bjj_oss

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import kr.bjj_oss.ui.components.dialog.AlertAction
import kr.bjj_oss.ui.components.dialog.AppAlertDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppAlertDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun outsideTapIsIgnoredAndBackUsesItsOwnCallback() {
        var action = ""
        compose.setContent {
            AppAlertDialog(
                title = { Text("대회 기록") },
                primary = AlertAction("삭제", { action = "delete" }),
                secondary = AlertAction("취소", { action = "cancel" }),
                destructive = true,
                onDismissRequest = { action = "back" },
            )
        }
        val cancel = compose.onNodeWithText("취소")
        val delete = compose.onNodeWithText("삭제")
        delete.assertHeightIsAtLeast(51.dp)
        val cancelBounds = cancel.getUnclippedBoundsInRoot()
        val deleteBounds = delete.getUnclippedBoundsInRoot()
        assertEquals((cancelBounds.right - cancelBounds.left).value, (deleteBounds.right - deleteBounds.left).value, 1f)
        // 창 왼쪽 여백에 실제 터치를 보내야 Compose 노드 밖에서 발생하는 닫힘 요청까지 검증된다.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val middle = instrumentation.targetContext.resources.displayMetrics.heightPixels / 2
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("input tap 2 $middle")
        ).use { it.readBytes() }
        compose.runOnIdle { assertEquals("", action) }
        cancel.performClick()
        compose.runOnIdle { assertEquals("cancel", action) }
        pressBack()
        compose.runOnIdle { assertEquals("back", action) }
    }
}
