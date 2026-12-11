package kr.bjj_oss.profile.viewmodel

import androidx.annotation.StringRes
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.profile.R

/** 신고 요청 뒤 화면에 보일 것(iOS UserProfileFeature reportResponse). */
internal sealed interface ReportOutcome {
    /** 차단하지 않은 회원 — 그 자리에서 차단을 한 번 묻는다. */
    data object OfferBlock : ReportOutcome
    data class Notice(@StringRes val message: Int) : ReportOutcome
}

/** [isBlocked]가 null(서버가 알려 주지 않음)이면 차단을 묻지 않는다 — 이미 차단한 회원일 수 있다. */
internal fun reportOutcome(result: AppResult<Unit>, isBlocked: Boolean?): ReportOutcome = when (result) {
    is AppResult.Success -> if (isBlocked == false) ReportOutcome.OfferBlock else ReportOutcome.Notice(R.string.public_profile_reported)
    // 이미 신고한 대상은 실패가 아니라 이미 처리된 상태라 안내만 한다.
    is AppResult.Failure -> ReportOutcome.Notice(
        if (result.error.serverCode == ALREADY_REPORTED) R.string.public_profile_already_reported
        else R.string.public_profile_report_failed
    )
}

/** 차단 · 해제 요청 결과 안내. 차단 요청에 서버가 차단 아님(false)을 돌려주면 실패로 본다(iOS · 웹과 같음). */
@StringRes
internal fun blockMessage(result: AppResult<Boolean>, blocked: Boolean, afterReport: Boolean): Int = when {
    !blocked -> if (result is AppResult.Success) R.string.public_profile_unblocked else R.string.public_profile_unblock_failed
    result is AppResult.Success && result.data -> if (afterReport) R.string.public_profile_reported_and_blocked else R.string.public_profile_blocked
    else -> R.string.public_profile_block_failed
}

internal const val ALREADY_REPORTED = "U0008"
