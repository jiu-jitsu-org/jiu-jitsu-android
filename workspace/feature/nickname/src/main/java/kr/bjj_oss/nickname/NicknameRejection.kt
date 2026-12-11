package kr.bjj_oss.nickname

import androidx.annotation.StringRes

/**
 * 서버가 닉네임을 거절한 이유(모두 HTTP 400). 가입 · 수정이 같은 안내를 쓴다(iOS handleError · handleEditError).
 * 이 셋은 입력을 고쳐야 풀리므로 버튼을 막고, 그 밖의 오류는 같은 닉네임으로 다시 시도할 수 있는 일시 오류로 본다.
 */
internal enum class NicknameRejection(@StringRes val messageRes: Int) {
    Duplicate(R.string.nickname_title_duplicate_error),
    Invalid(R.string.nickname_title_validate_error),
    Forbidden(R.string.nickname_title_forbidden_error),
}

internal fun nicknameRejection(serverCode: String?): NicknameRejection? = when (serverCode) {
    "R0003" -> NicknameRejection.Duplicate
    "R0004" -> NicknameRejection.Invalid
    "C0016" -> NicknameRejection.Forbidden
    else -> null
}
