package kr.bjj_oss.nickname.model

import kr.bjj_oss.model.AppError
import kr.bjj_oss.nickname.R

/**
 * 현재 입력을 고쳐야 하는 이유. 가입과 수정 화면은 [messageRes]로 사유를 안내하고,
 * 이 상태가 유지되는 동안 입력 글자를 회색으로 표시하고 제출 버튼을 비활성화한다.
 */
enum class NicknameRejection(val messageRes: Int) : NickNameState {
    Duplicate(R.string.nickname_title_duplicate_error),
    Forbidden(R.string.nickname_title_forbidden_error),
    InvalidFormat(R.string.nickname_title_validate_error),
}

/**
 * 중복 확인과 최종 제출 모두 데이터 계층이 읽어 둔 서버 코드로 거절 사유를 결정한다.
 * 같은 HTTP 400에 여러 사유가 있으므로 응답 문구가 바뀌어도 유지되는 코드를 사용한다.
 * null이면 호출한 화면에서 가입 만료, 계정 정지 또는 재시도 가능한 오류 처리를 이어간다.
 */
internal fun AppError.nicknameRejection(): NicknameRejection? {
    if (httpCode != 400) return null
    return when (serverCode) {
        "R0003" -> NicknameRejection.Duplicate
        "C0016" -> NicknameRejection.Forbidden
        "R0004" -> NicknameRejection.InvalidFormat
        else -> null
    }
}

sealed interface NickNameState {
    /** 닉네임 입력 상태 - 기본 */
    data object Idle : NickNameState
    /** 닉네임 입력 상태 - 유효성 검사 성공 */
    data object ValidationSuccess : NickNameState
    /** 닉네임 입력 상태 - 중복 검사 성공 && Sign Up */
    data class Succeed(val nickname: String?) : NickNameState
    data class Restart(val messageRes: Int) : NickNameState
    /** Sign Up Server Error */
    data class Error(val message: String, val code: Int? = null,) : NickNameState
}