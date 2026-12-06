package com.campushangout.server.profile.service

import com.campushangout.server.account.exception.AccountErrorCode
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.profile.dto.UserProfileResponse
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.exception.ProfileErrorCode
import com.campushangout.server.profile.repository.UserProfileRepository
import com.campushangout.server.profile.storage.ProfilePhotoStorage
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import java.nio.file.Path

/** Upload, remove and serve profile photos. Only approved users with a profile have one. */
@Service
class ProfilePhotoService(
    private val userRepository: UserRepository,
    private val userProfileRepository: UserProfileRepository,
    private val storage: ProfilePhotoStorage,
    private val profileService: ProfileService,
) {

    data class Photo(val path: Path, val mediaType: MediaType)

    @Transactional
    fun upload(userId: Long, file: MultipartFile): UserProfileResponse {
        val profile = myProfile(userId)
        if (file.isEmpty) throw BusinessException(ProfileErrorCode.PROFILE_PHOTO_INVALID)
        if (file.size > MAX_BYTES) throw BusinessException(ProfileErrorCode.PROFILE_PHOTO_TOO_LARGE)
        val bytes = file.bytes
        // The content decides, not the name or the declared type.
        val extension = when {
            isJpeg(bytes) -> "jpg"
            isPng(bytes) -> "png"
            else -> throw BusinessException(ProfileErrorCode.PROFILE_PHOTO_INVALID)
        }
        val previous = profile.photoKey
        val key = storage.save(bytes, extension)
        profile.photoKey = key
        afterCommit(onCommit = { storage.delete(previous) }, onRollback = { storage.delete(key) })
        return profileService.getMyProfile(userId)
    }

    @Transactional
    fun remove(userId: Long): UserProfileResponse {
        val profile = myProfile(userId)
        val previous = profile.photoKey
        profile.photoKey = null
        afterCommit(onCommit = { storage.delete(previous) }, onRollback = {})
        return profileService.getMyProfile(userId)
    }

    /** Someone's photo. Not found when they are not approved, have no profile or no photo. */
    @Transactional(readOnly = true)
    fun photo(userId: Long): Photo {
        val user = userRepository.findById(userId).orElse(null)
        val profile = userProfileRepository.findById(userId).orElse(null)
        val key = profile?.photoKey
        if (user == null || !user.verified || key == null) throw BusinessException(ProfileErrorCode.PROFILE_PHOTO_NOT_FOUND)
        val path = storage.find(key) ?: throw BusinessException(ProfileErrorCode.PROFILE_PHOTO_NOT_FOUND)
        val type = if (key.endsWith(".png")) MediaType.IMAGE_PNG else MediaType.IMAGE_JPEG
        return Photo(path, type)
    }

    private fun myProfile(userId: Long): UserProfile {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException(ProfileErrorCode.PROFILE_USER_NOT_FOUND)
        }
        if (!user.verified) throw BusinessException(AccountErrorCode.VERIFY_NOT_APPROVED)
        return userProfileRepository.findById(userId).orElseThrow {
            BusinessException(ProfileErrorCode.PROFILE_NOT_FOUND)
        }
    }

    /** Files are not transactional: delete the old one only after the database change is saved. */
    private fun afterCommit(onCommit: () -> Unit, onRollback: () -> Unit) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            onCommit()
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCompletion(status: Int) {
                    if (status == TransactionSynchronization.STATUS_COMMITTED) onCommit() else onRollback()
                }
            },
        )
    }

    private fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()

    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= PNG_SIGNATURE.size && PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }

    private companion object {
        const val MAX_BYTES = 5L * 1024 * 1024
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
