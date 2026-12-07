package com.campushangout.server.account.exception

import com.campushangout.server.common.error.ApiErrorCode
import org.springframework.http.HttpStatus

enum class AccountErrorCode(
    override val status: HttpStatus,
    override val message: String,
) : ApiErrorCode {

    AUTH_DUPLICATE_EMAIL(
        HttpStatus.CONFLICT,
        "이미 가입된 이메일입니다."
    ),
    AUTH_INVALID_CREDENTIALS(
        HttpStatus.UNAUTHORIZED,
        "이메일 또는 비밀번호가 올바르지 않습니다."
    ),
    // 401이 아닌 400: 앱이 401을 받으면 로그아웃하므로, 탈퇴 화면에서 다시 입력할 수 있게 한다
    ACCOUNT_PASSWORD_MISMATCH(
        HttpStatus.BAD_REQUEST,
        "비밀번호가 올바르지 않습니다."
    ),
    VERIFY_INVALID_IMAGE(
        HttpStatus.BAD_REQUEST,
        "JPG 또는 PNG 학생증 이미지만 제출할 수 있습니다."
    ),
    VERIFY_ALREADY_SUBMITTED(
        HttpStatus.CONFLICT,
        "이미 학생증 인증을 신청했습니다."
    ),
    VERIFY_USER_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "사용자를 찾을 수 없습니다."
    ),
    VERIFY_PROFILE_REQUIRED(
        HttpStatus.CONFLICT,
        "프로필 등록을 먼저 완료해주세요."
    ),
    VERIFY_NOT_APPROVED(
        HttpStatus.FORBIDDEN,
        "학생증 승인 후 이용할 수 있습니다."
    ),
    VERIFY_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "학생증 인증 신청을 찾을 수 없습니다."
    ),
    VERIFY_ALREADY_REVIEWED(
        HttpStatus.CONFLICT,
        "이미 심사가 완료된 인증 신청입니다."
    ),
    ;

    override val code: String get() = name
}
