package com.campushangout.server.profile.service

import com.campushangout.server.contract.user.UserDeletingEvent
import com.campushangout.server.profile.repository.UserInterestRepository
import com.campushangout.server.profile.repository.UserLanguageRepository
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.profile.storage.ProfilePhotoStorage
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/** Account deletion: the profile, its languages, interests and photo go too. */
@Component
class ProfileAccountCleanup(
    private val userProfileRepository: UserProfileRepository,
    private val userLanguageRepository: UserLanguageRepository,
    private val userInterestRepository: UserInterestRepository,
    private val storage: ProfilePhotoStorage,
) {

    @EventListener
    fun on(event: UserDeletingEvent) {
        val userId = event.userId
        userInterestRepository.deleteAllByIdUserId(userId)
        userLanguageRepository.deleteAllByIdUserId(userId)
        val photoKey = userProfileRepository.findById(userId).orElse(null)?.photoKey
        if (userProfileRepository.existsById(userId)) userProfileRepository.deleteById(userId)
        userProfileRepository.flush()
        if (photoKey == null) return
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(photoKey)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() = storage.delete(photoKey)
            },
        )
    }
}
