package com.campushangout.server.account.exception

import com.campushangout.server.common.error.BusinessException

class InvalidStudentIdImageException :
    BusinessException(
        AccountErrorCode.VERIFY_INVALID_IMAGE
    )

class StudentVerificationAlreadySubmittedException :
    BusinessException(
        AccountErrorCode.VERIFY_ALREADY_SUBMITTED
    )

class StudentVerificationUserNotFoundException :
    BusinessException(
        AccountErrorCode.VERIFY_USER_NOT_FOUND
    )
