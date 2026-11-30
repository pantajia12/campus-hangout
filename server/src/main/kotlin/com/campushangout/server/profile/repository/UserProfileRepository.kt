package com.campushangout.server.profile.repository

import com.campushangout.server.profile.entity.UserProfile
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserProfileRepository : JpaRepository<UserProfile, Long> {

    /** Profiles of approved users except [excluded] (never empty: the caller is always in it), newest user first. */
    @Query(
        """
        select p from UserProfile p
        where p.userId not in :excluded
          and exists (select u.userId from com.campushangout.server.account.entity.User u where u.userId = p.userId and u.verified = true)
        order by p.userId desc
        """
    )
    fun findVisibleExcept(@Param("excluded") excluded: Collection<Long>, pageable: Pageable): List<UserProfile>
}
