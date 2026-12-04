package com.campushangout.android.core.ui

import com.campushangout.android.core.model.Category
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Meetups happen in Seoul, so their times are always shown in Korea time (Figma "Time KST"). */
val MEETUP_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

private fun isKorean(): Boolean = Locale.getDefault().language == "ko"

/** "Sat, Nov 21, 14:00" / "11월 21일 (토) 14:00". */
fun formatMeetupTime(isoUtc: String?): String {
    if (isoUtc.isNullOrBlank()) return ""
    return runCatching {
        val pattern = if (isKorean()) "M월 d일 (E) HH:mm" else "EEE, MMM d, HH:mm"
        DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).withZone(MEETUP_ZONE).format(Instant.parse(isoUtc))
    }.getOrDefault(isoUtc)
}

/** "Sat, Nov 21, 2026" / "2026년 11월 21일 (토)". */
fun formatMeetupDate(date: LocalDate): String {
    val pattern = if (isKorean()) "yyyy년 M월 d일 (E)" else "EEE, MMM d, yyyy"
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)
}

/** "14:00". */
fun formatMeetupClock(time: LocalTime): String = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(time)

/** Korea date and time -> the UTC instant the server expects ("2026-11-21T05:00:00Z"). */
fun meetupInstant(date: LocalDate, time: LocalTime): String =
    date.atTime(time).atZone(MEETUP_ZONE).toInstant().toString()

/** The server's UTC instant -> Korea date and time, for editing. */
fun meetupDateTime(isoUtc: String?): Pair<LocalDate, LocalTime>? = runCatching {
    val local = Instant.parse(isoUtc).atZone(MEETUP_ZONE)
    local.toLocalDate() to local.toLocalTime().withSecond(0).withNano(0)
}.getOrNull()

/** Category label in the phone's language. */
fun Category.label(): String = if (Locale.getDefault().language == "ko") nameKo else name

/** Country name for an ISO code ("KR" -> "South Korea" / "대한민국"); other text is shown as typed. */
fun countryName(code: String?): String {
    if (code.isNullOrBlank()) return ""
    if (code.length != 2) return code
    return runCatching { Locale.Builder().setRegion(code).build().displayCountry }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: code
}

data class Country(val code: String, val name: String)

/** All countries, sorted by their name in the phone's language. */
fun allCountries(): List<Country> =
    Locale.getISOCountries()
        .map { Country(it, countryName(it)) }
        .sortedBy { it.name }

// Chat times follow the phone's clock and time zone, like any messenger.

/** The server's UTC instant as a date and time on this phone, or null if it is not a time. */
fun chatLocalDateTime(isoUtc: String?, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime? =
    runCatching { LocalDateTime.ofInstant(Instant.parse(isoUtc), zone) }.getOrNull()

/** "14:05" under a message. */
fun formatChatClock(time: LocalDateTime): String = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(time)

/** Day divider in a chat: "Friday, November 6" / "11월 6일 금요일", with the year when it is not this year. */
fun formatChatDay(date: LocalDate, today: LocalDate): String {
    val sameYear = date.year == today.year
    val pattern = when {
        isKorean() -> if (sameYear) "M월 d일 EEEE" else "yyyy년 M월 d일 EEEE"
        else -> if (sameYear) "EEEE, MMMM d" else "EEEE, MMMM d, yyyy"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)
}

/** Date of an older chat in My chats: "Nov 6" / "11월 6일", with the year when it is not this year. */
fun formatChatShortDate(date: LocalDate, today: LocalDate): String {
    val sameYear = date.year == today.year
    val pattern = when {
        isKorean() -> if (sameYear) "M월 d일" else "yyyy. M. d."
        else -> if (sameYear) "MMM d" else "MMM d, yyyy"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)
}

/** How long ago something happened, for "15 min ago" on a Knock. */
sealed interface TimeAgo {
    data object JustNow : TimeAgo
    data class Minutes(val count: Int) : TimeAgo
    data class Hours(val count: Int) : TimeAgo
    /** A day or more ago: shown as a date ("Nov 6"). */
    data class OnDay(val date: LocalDate) : TimeAgo
}

/** Under a minute: just now. Under an hour: minutes. Under a day: hours. Older, or a clock that is ahead: the date. */
fun timeAgo(isoUtc: String?, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): TimeAgo? {
    val then = runCatching { Instant.parse(isoUtc) }.getOrNull() ?: return null
    val minutes = Duration.between(then, now).toMinutes()
    return when {
        minutes < 1 -> TimeAgo.JustNow
        minutes < 60 -> TimeAgo.Minutes(minutes.toInt())
        minutes < 24 * 60 -> TimeAgo.Hours((minutes / 60).toInt())
        else -> TimeAgo.OnDay(then.atZone(zone).toLocalDate())
    }
}
