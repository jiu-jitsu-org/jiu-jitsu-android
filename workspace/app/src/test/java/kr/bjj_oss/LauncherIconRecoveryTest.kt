package kr.bjj_oss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherIconRecoveryTest {
    private val belts = listOf("White", "Blue", "Purple", "Brown", "Black")

    @Test fun leavesEverySingleIconUntouched() {
        for (alias in belts + "Default") assertNull(recoveryTarget(listOf(alias)))
    }

    @Test fun restoresDefaultWhenAllDisabled() {
        assertEquals("Default", recoveryTarget(emptyList()))
    }

    @Test fun keepsOnlyBeltWhenDefaultIsAlsoEnabled() {
        for (belt in belts) assertEquals(belt, recoveryTarget(listOf("Default", belt)))
    }

    @Test fun fallsBackToDefaultForAmbiguousBelts() {
        assertEquals("Default", recoveryTarget(listOf("Blue", "Purple")))
        assertEquals("Default", recoveryTarget(belts + "Default"))
    }
}
