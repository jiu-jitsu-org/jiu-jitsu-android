package kr.bjj_oss.profile.viewmodel

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.profile.R
import org.junit.Assert.assertEquals
import org.junit.Test

class PublicProfileOutcomeTest {
    private fun failure(code: String? = null) = AppResult.Failure(AppError(AppErrorKind.HTTP, httpCode = 400, serverCode = code))

    @Test fun reportOnUnblockedMemberOffersBlock() {
        assertEquals(ReportOutcome.OfferBlock, reportOutcome(AppResult.Success(Unit), isBlocked = false))
    }

    @Test fun reportOnBlockedOrUnknownMemberOnlyNotifies() {
        val notice = ReportOutcome.Notice(R.string.public_profile_reported)
        assertEquals(notice, reportOutcome(AppResult.Success(Unit), isBlocked = true))
        assertEquals(notice, reportOutcome(AppResult.Success(Unit), isBlocked = null))
    }

    @Test fun alreadyReportedIsNoticeNotFailure() {
        assertEquals(ReportOutcome.Notice(R.string.public_profile_already_reported), reportOutcome(failure("U0008"), false))
        assertEquals(ReportOutcome.Notice(R.string.public_profile_report_failed), reportOutcome(failure("U0011"), false))
        assertEquals(ReportOutcome.Notice(R.string.public_profile_report_failed),
            reportOutcome(AppResult.Failure(AppError(AppErrorKind.NETWORK)), false))
    }

    @Test fun blockMessagesFollowRequestAndResult() {
        assertEquals(R.string.public_profile_blocked, blockMessage(AppResult.Success(true), blocked = true, afterReport = false))
        assertEquals(R.string.public_profile_reported_and_blocked, blockMessage(AppResult.Success(true), blocked = true, afterReport = true))
        // 차단을 요청했는데 차단 아님이 오면 실패로 안내한다.
        assertEquals(R.string.public_profile_block_failed, blockMessage(AppResult.Success(false), blocked = true, afterReport = true))
        assertEquals(R.string.public_profile_block_failed, blockMessage(failure(), blocked = true, afterReport = false))
        assertEquals(R.string.public_profile_unblocked, blockMessage(AppResult.Success(false), blocked = false, afterReport = false))
        assertEquals(R.string.public_profile_unblock_failed, blockMessage(failure(), blocked = false, afterReport = false))
    }
}
