package com.campushangout.server.profile.service

import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.account.exception.AccountErrorCode
import com.campushangout.server.profile.exception.ProfileErrorCode
import com.campushangout.server.profile.dto.*
import com.campushangout.server.profile.entity.*
import com.campushangout.server.profile.repository.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode

@Service
class ProfileService(
    private val userRepository: UserRepository,
    private val userProfileRepository: UserProfileRepository,
    private val languageRepository: LanguageRepository,
    private val interestRepository: InterestRepository,
    private val userLanguageRepository: UserLanguageRepository,
    private val userInterestRepository: UserInterestRepository
) {

    @Transactional(readOnly = true)
    fun getMyProfile(userId: Long): UserProfileResponse {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException(
                ProfileErrorCode.PROFILE_USER_NOT_FOUND
            )
        }

        val profile = userProfileRepository.findById(userId).orElse(null)

        return UserProfileResponse(
            userId = userId,
            email = user.email,
            verified = user.verified,
            profile = profile?.let {
                ProfileDetail(
                    name = it.name,
                    nationality = it.nationality,
                    major = it.major,
                    bio = it.bio,
                    color = it.color.toInt(),
                    languageIds = userLanguageRepository
                        .findAllByIdUserId(userId)
                        .map { relation -> relation.id.languageId }
                        .sorted(),
                    interestIds = userInterestRepository
                        .findAllByIdUserId(userId)
                        .map { relation -> relation.id.interestId }
                        .sorted(),
                    nickname = it.nickname,
                    photoUrl = ProfilePhotoUrls.of(userId, it.photoKey)
                )
            }
        )
    }

    @Transactional
    fun createProfile(
        userId: Long,
        request: CreateProfileRequest
    ): UserProfileResponse {

        if (!userRepository.existsById(userId)) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_USER_NOT_FOUND
            )
        }

        if (userProfileRepository.existsById(userId)) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_ALREADY_EXISTS
            )
        }

        val languageIds = request.languageIds.distinct()

        if (languageIds.isEmpty()) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_LANGUAGE_REQUIRED
            )
        }

        if (
            languageRepository.findAllById(languageIds).size
            != languageIds.size
        ) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_INVALID_LANGUAGE
            )
        }

        userProfileRepository.save(
            UserProfile(
                userId = userId,
                name = request.name,
                nationality = request.nationality,
                major = request.major,
                bio = null,
                color = 1.toShort()
            )
        )

        userLanguageRepository.saveAll(
            languageIds.map { languageId ->
                UserLanguage(
                    UserLanguageId(
                        userId = userId,
                        languageId = languageId
                    )
                )
            }
        )

        return getMyProfile(userId)
    }

    @Transactional
    fun patchProfile(
        userId: Long,
        request: JsonNode
    ): UserProfileResponse {

        val user = userRepository.findById(userId).orElseThrow {
            BusinessException(
                ProfileErrorCode.PROFILE_USER_NOT_FOUND
            )
        }

        if (!user.verified) {
            throw BusinessException(
                AccountErrorCode.VERIFY_NOT_APPROVED
            )
        }

        val profile = userProfileRepository.findById(userId).orElseThrow {
            BusinessException(
                ProfileErrorCode.PROFILE_NOT_FOUND
            )
        }

        if (!request.isObject) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_INVALID_BODY
            )
        }

        val allowedFields = setOf(
            "bio",
            "color",
            "interestIds",
            "nickname"
        )

        val fieldNames = request.properties()
            .map { it.key }
            .toSet()

        if (!allowedFields.containsAll(fieldNames)) {
            throw BusinessException(
                ProfileErrorCode.PROFILE_INVALID_FIELD
            )
        }

        // 자기소개: 생략하면 유지, null이면 삭제
        if (request.has("bio")) {
            val bioNode = request.get("bio")

            if (!bioNode.isNull && !bioNode.isTextual) {
                throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_BIO
                )
            }

            profile.bio = if (bioNode.isNull) {
                null
            } else {
                bioNode.asText()
            }
        }

        // 닉네임: 생략하면 유지, null 또는 빈 문자열이면 삭제(실명이 보임), 2~20자
        if (request.has("nickname")) {
            val nicknameNode = request.get("nickname")

            if (!nicknameNode.isNull && !nicknameNode.isTextual) {
                throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_NICKNAME
                )
            }

            val nickname = if (nicknameNode.isNull) null else nicknameNode.asText().trim()

            profile.nickname = when {
                nickname.isNullOrEmpty() -> null
                nickname.length !in NICKNAME_MIN_LENGTH..NICKNAME_MAX_LENGTH ||
                    nickname.any { it.isISOControl() } -> throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_NICKNAME
                )
                else -> nickname
            }
        }

        // 색상: 1~4
        if (request.has("color")) {
            val colorNode = request.get("color")

            if (
                !colorNode.isIntegralNumber ||
                !colorNode.canConvertToInt() ||
                colorNode.asInt() !in 1..4
            ) {
                throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_COLOR
                )
            }

            profile.color = colorNode.asInt().toShort()
        }

        // 관심사: 생략하면 유지, []이면 전체 해제
        if (request.has("interestIds")) {
            val interestsNode = request.get("interestIds")

            if (!interestsNode.isArray) {
                throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_INTEREST_IDS
                )
            }

            val interestIds = mutableListOf<Long>()

            for (interestNode in interestsNode) {
                if (
                    !interestNode.isIntegralNumber ||
                    !interestNode.canConvertToLong()
                ) {
                    throw BusinessException(
                        ProfileErrorCode.PROFILE_INVALID_INTEREST_IDS
                    )
                }

                interestIds.add(interestNode.asLong())
            }

            val distinctInterestIds = interestIds.distinct()

            if (
                interestRepository.findAllById(distinctInterestIds).size
                != distinctInterestIds.size
            ) {
                throw BusinessException(
                    ProfileErrorCode.PROFILE_INVALID_INTEREST
                )
            }

            userInterestRepository.deleteAllByIdUserId(userId)
            userInterestRepository.flush()

            userInterestRepository.saveAll(
                distinctInterestIds.map { interestId ->
                    UserInterest(
                        UserInterestId(
                            userId = userId,
                            interestId = interestId
                        )
                    )
                }
            )
        }

        return getMyProfile(userId)
    }

    @Transactional(readOnly = true)
    fun getLanguages(): List<OptionResponse> =
        languageRepository.findAll()
            .sortedBy { it.languageId }
            .map {
                OptionResponse(
                    id = requireNotNull(it.languageId),
                    name = it.languageName
                )
            }

    @Transactional(readOnly = true)
    fun getInterests(): List<OptionResponse> =
        interestRepository.findAll()
            .sortedBy { it.interestId }
            .map {
                OptionResponse(
                    id = requireNotNull(it.interestId),
                    name = it.interestName
                )
            }

    private companion object {
        const val NICKNAME_MIN_LENGTH = 2
        const val NICKNAME_MAX_LENGTH = 20
    }
}
