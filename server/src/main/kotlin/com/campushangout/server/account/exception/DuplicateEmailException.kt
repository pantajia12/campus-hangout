package com.campushangout.server.account.exception

import com.campushangout.server.common.error.BusinessException

class DuplicateEmailException : BusinessException(
    AccountErrorCode.AUTH_DUPLICATE_EMAIL
)
