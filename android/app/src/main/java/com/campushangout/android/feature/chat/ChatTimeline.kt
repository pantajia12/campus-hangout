package com.campushangout.android.feature.chat

import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.isSystem
import com.campushangout.android.core.ui.chatLocalDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** A message typed here that the server has not confirmed yet, or that failed to send. */
data class PendingMessage(val localId: Long, val content: String, val failed: Boolean = false)

/** One line of the chat list, oldest first. [key] is stable so the list keeps its scroll position. */
sealed interface ChatRow {
    val key: String

    data class Day(val date: LocalDate) : ChatRow {
        override val key: String get() = "day-$date"
    }

    /**
     * [first]: first of a run from the same person (show their name and avatar).
     * [last]: last of the run (show the time under it).
     */
    data class Message(
        val message: ChatMessage,
        val time: LocalDateTime?,
        val first: Boolean,
        val last: Boolean,
    ) : ChatRow {
        override val key: String get() = "m-${message.id}"
    }

    data class Pending(val pending: PendingMessage) : ChatRow {
        override val key: String get() = "p-${pending.localId}"
    }

    /** "Read up to here": above the first message that was unread when the chat opened. */
    data object Unread : ChatRow {
        override val key: String get() = "unread"
    }
}

/** Messages from one person within this time read as one run. */
private val RUN_GAP: Duration = Duration.ofMinutes(5)

/**
 * Turns messages (oldest first) into rows: a divider at each new day, and runs of messages from the
 * same person so the name is shown once and the time once. Pending messages go last.
 * [firstUnreadId]: the "read up to here" line goes right above this message (and its runs start fresh).
 */
fun buildChatRows(
    messages: List<ChatMessage>,
    pending: List<PendingMessage>,
    zone: ZoneId = ZoneId.systemDefault(),
    firstUnreadId: Long? = null,
): List<ChatRow> {
    val rows = ArrayList<ChatRow>(messages.size + pending.size + 8)
    val times = messages.map { chatLocalDateTime(it.createdAt, zone) }
    var lastDay: LocalDate? = null
    messages.forEachIndexed { index, message ->
        val time = times[index]
        val day = time?.toLocalDate()
        if (day != null && day != lastDay) {
            rows += ChatRow.Day(day)
            lastDay = day
        }
        val unreadStartsHere = message.id == firstUnreadId
        if (unreadStartsHere) rows += ChatRow.Unread
        val previous = messages.getOrNull(index - 1)
        val next = messages.getOrNull(index + 1)
        rows += ChatRow.Message(
            message = message,
            time = time,
            first = unreadStartsHere || !sameRun(previous, times.getOrNull(index - 1), message, time),
            last = next?.id == firstUnreadId || !sameRun(message, time, next, times.getOrNull(index + 1)),
        )
    }
    pending.forEach { rows += ChatRow.Pending(it) }
    return rows
}

private fun sameRun(a: ChatMessage?, aTime: LocalDateTime?, b: ChatMessage?, bTime: LocalDateTime?): Boolean {
    if (a == null || b == null || aTime == null || bTime == null) return false
    if (a.isSystem || b.isSystem) return false
    val aSender = a.sender?.memberId ?: return false
    if (aSender != b.sender?.memberId) return false
    if (aTime.toLocalDate() != bTime.toLocalDate()) return false
    return Duration.between(aTime, bTime).abs() <= RUN_GAP
}

/** Adds [incoming] to [current] without duplicates, sorted by id (the server's order). */
fun mergeMessages(current: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
    if (incoming.isEmpty()) return current
    val byId = LinkedHashMap<Long, ChatMessage>(current.size + incoming.size)
    current.forEach { byId[it.id] = it }
    incoming.forEach { byId[it.id] = it }
    return byId.values.sortedBy { it.id }
}
