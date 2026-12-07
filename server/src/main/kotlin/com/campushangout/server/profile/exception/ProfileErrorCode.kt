package com.campushangout.server.profile.exception

import com.campushangout.server.common.error.ApiErrorCode
import org.springframework.http.HttpStatus

enum class ProfileErrorCode(
    override val status: HttpStatus,
    override val message: String,
) : ApiErrorCode {

    PROFILE_USER_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "사용자를 찾을 수 없습니다."
    ),
    PROFILE_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "프로필을 찾을 수 없습니다."
    ),
    PROFILE_ALREADY_EXISTS(
        HttpStatus.CONFLICT,
        "이미 등록된 프로필입니다."
    ),
    PROFILE_LANGUAGE_REQUIRED(
        HttpStatus.BAD_REQUEST,
        "언어를 하나 이상 선택해주세요."
    ),
    PROFILE_INVALID_LANGUAGE(
        HttpStatus.BAD_REQUEST,
        "존재하지 않는 언어가 포함되어 있습니다."
    ),
    PROFILE_INVALID_BODY(
        HttpStatus.BAD_REQUEST,
        "요청 본문은 객체여야 합니다."
    ),
    PROFILE_INVALID_FIELD(
        HttpStatus.BAD_REQUEST,
        "수정할 수 없는 프로필 항목이 포함되어 있습니다."
    ),
    PROFILE_INVALID_BIO(
        HttpStatus.BAD_REQUEST,
        "자기소개는 문자열 또는 null이어야 합니다."
    ),
    PROFILE_INVALID_COLOR(
        HttpStatus.BAD_REQUEST,
        "프로필 색상은 1부터 4까지 선택할 수 있습니다."
    ),
    PROFILE_INVALID_INTEREST_IDS(
        HttpStatus.BAD_REQUEST,
        "관심사 ID는 정수 배열이어야 합니다."
    ),
    PROFILE_INVALID_INTEREST(
        HttpStatus.BAD_REQUEST,
        "존재하지 않는 관심사가 포함되어 있습니다."
    ),
    PROFILE_INVALID_NICKNAME(
        HttpStatus.BAD_REQUEST,
        "닉네임은 2자 이상 20자 이하로 입력해주세요."
    ),
    PROFILE_PHOTO_INVALID(
        HttpStatus.BAD_REQUEST,
        "JPG 또는 PNG 사진만 올릴 수 있습니다."
    ),
    PROFILE_PHOTO_TOO_LARGE(
        HttpStatus.BAD_REQUEST,
        "사진은 5MB 이하만 올릴 수 있습니다."
    ),
    PROFILE_PHOTO_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "프로필 사진이 없습니다."
    ),
    ;

    override val code: String get() = name
}
