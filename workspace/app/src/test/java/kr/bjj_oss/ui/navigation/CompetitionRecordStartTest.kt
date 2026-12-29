package kr.bjj_oss.ui.navigation

import kr.bjj_oss.profile.screen.CompetitionEditorDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompetitionRecordStartTest {
    @Test fun divisionUsesTheLinkedCompetitionIdWhenAvailable() {
        val manual = CompetitionEditorDestination(groupKey = "2026|open")
        assertEquals(mapOf("from" to "division_add"), manual.startParameters())
        assertEquals(
            mapOf("from" to "division_add", "competition_id" to "comp_42"),
            manual.copy(divisionCompetitionId = 42).startParameters(),
        )
    }

    @Test fun newRecordsKeepTheirEntryPointAndEditsDoNotStartARecord() {
        assertEquals(mapOf("from" to "my_profile"), CompetitionEditorDestination().startParameters())
        assertEquals(mapOf("from" to "record", "competition_id" to "comp_42"),
            CompetitionEditorDestination(webId = 42).startParameters())
        assertNull(CompetitionEditorDestination(originalIndex = 0).startParameters())
    }
}
