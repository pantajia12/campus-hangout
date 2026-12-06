package com.campushangout.server.profile.service

import com.campushangout.server.contract.user.MatchProfile
import com.campushangout.server.contract.user.MatchProfileDirectory
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.profile.entity.UserProfile
import com.campushangout.server.profile.repository.UserInterestRepository
import com.campushangout.server.profile.repository.UserLanguageRepository
import com.campushangout.server.profile.repository.UserProfileRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Profile area's implementation of [MatchProfileDirectory]. Owner: profile area.
 * Three queries per call (profiles, languages, interests), whatever the number of users.
 */
@Service
@Transactional(readOnly = true)
class ProfileMatchDirectory(
    private val userDirectory: UserDirectory,
    private val userProfileRepository: UserProfileRepository,
    private val userLanguageRepository: UserLanguageRepository,
    private val userInterestRepository: UserInterestRepository,
) : MatchProfileDirectory {

    override fun getMatchProfile(userId: Long): MatchProfile? {
        val summary = userDirectory.getSummary(userId) ?: return null
        return withTags(listOf(summary)).firstOrNull()
    }

    override fun findCandidates(excludeUserIds: Collection<Long>, limit: Int): List<MatchProfile> {
        if (limit <= 0) return emptyList()
        // JPQL "not in" needs at least one value; 0 is never a user id.
        val excluded = excludeUserIds.toSet().ifEmpty { setOf(0L) }
        val profiles = userProfileRepository.findVisibleExcept(excluded, PageRequest.of(0, limit))
        return withTags(profiles.map { it.toSummary() })
    }

    private fun withTags(summaries: List<UserSummary>): List<MatchProfile> {
        if (summaries.isEmpty()) return emptyList()
        val ids = summaries.map { it.userId }
        val languages = userLanguageRepository.findAllByIdUserIdIn(ids).groupBy({ it.id.userId }, { it.id.languageId })
        val interests = userInterestRepository.findAllByIdUserIdIn(ids).groupBy({ it.id.userId }, { it.id.interestId })
        return summaries.map { summary ->
            MatchProfile(
                summary = summary,
                languageIds = languages[summary.userId].orEmpty().toSet(),
                interestIds = interests[summary.userId].orEmpty().toSet(),
            )
        }
    }

    // Same fields as ProfileUserDirectory, so a user looks the same everywhere.
    private fun UserProfile.toSummary() = UserSummary(
        userId = userId,
        displayName = name,
        nationality = nationality,
        major = major,
        avatarColor = color.toInt(),
        nickname = nickname,
        photoUrl = ProfilePhotoUrls.of(userId, photoKey),
    )
}
