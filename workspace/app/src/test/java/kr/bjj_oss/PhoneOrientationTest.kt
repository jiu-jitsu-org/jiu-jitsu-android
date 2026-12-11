package kr.bjj_oss

import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneOrientationTest {
    @Test fun locksPhonesToPortraitInEitherOrientation() {
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, phoneLockedOrientation(360f, 800f))
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, phoneLockedOrientation(800f, 360f))
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, phoneLockedOrientation(320f, 568f))
    }

    @Test fun locksJustBelowLargeScreenBoundary() {
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, phoneLockedOrientation(599.9f, 960f))
    }

    @Test fun leavesLargeScreensUnlocked() {
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, phoneLockedOrientation(600f, 960f))
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, phoneLockedOrientation(673f, 841f))
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, phoneLockedOrientation(1280f, 800f))
    }
}
