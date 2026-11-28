package com.campushangout.server.social.room.repository

import com.campushangout.server.social.room.RoomRules
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.RoomType
import jakarta.persistence.EntityManager
import jakarta.persistence.criteria.Predicate
import org.springframework.stereotype.Repository
import java.time.Instant

/** Explore search with optional filters, built with the standard JPA Criteria API. */
@Repository
class RoomQueryRepository(
    private val entityManager: EntityManager,
) {

    /** Returns the requested page and whether another page exists. */
    fun explore(now: Instant, categoryId: Long?, query: String?, page: Int, size: Int): Pair<List<ChatRoom>, Boolean> {
        val cb = entityManager.criteriaBuilder
        val cq = cb.createQuery(ChatRoom::class.java)
        val room = cq.from(ChatRoom::class.java)

        val conditions = mutableListOf<Predicate>(
            cb.equal(room.get<RoomType>("type"), RoomType.GROUP),
            cb.isFalse(room.get<Boolean>("canceled")),
            cb.greaterThanOrEqualTo(room.get<Instant>("startsAt"), now.minus(RoomRules.ENDED_AFTER)),
        )
        if (categoryId != null) {
            conditions += cb.equal(room.get<Long>("categoryId"), categoryId)
        }
        if (!query.isNullOrBlank()) {
            val pattern = "%" + escapeLike(query.trim().lowercase()) + "%"
            conditions += cb.or(
                cb.like(cb.lower(room.get<String>("title")), pattern, ESCAPE),
                cb.like(cb.lower(room.get<String>("description")), pattern, ESCAPE),
            )
        }

        cq.select(room)
            .where(*conditions.toTypedArray())
            .orderBy(cb.asc(room.get<Instant>("startsAt")), cb.asc(room.get<Long>("roomId")))

        val rows = entityManager.createQuery(cq)
            .setFirstResult(page * size)
            .setMaxResults(size + 1)
            .resultList

        return rows.take(size) to (rows.size > size)
    }

    private fun escapeLike(text: String): String =
        text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private companion object {
        const val ESCAPE = '\\'
    }
}
