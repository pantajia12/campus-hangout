package com.campushangout.server.account.exception

import com.campushangout.server.common.error.BusinessException

class InvalidCredentialsException(
    message: String = AccountErrorCode.AUTH_INVALID_CREDENTIALS.message
) : BusinessException(
    AccountErrorCode.AUTH_INVALID_CREDENTIALS,
    message
)
