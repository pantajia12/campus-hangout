package com.campushangout.server.contract.user

/**
 * Published by the account area when a user deletes their account, inside the same transaction and before
 * the user row is removed. Each area deletes its own data for [userId] in a listener, so no area needs to
 * import another (Team Guide section 5). A listener that fails rolls the whole deletion back.
 */
data class UserDeletingEvent(val userId: Long)
