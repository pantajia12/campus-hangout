package com.campushangout.android.core.ui

import com.campushangout.android.core.model.Category
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Meetups happen in Seoul, so their times are always shown in Korea time (Figma "Time · KST"). */
val MEETUP_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

private fun isKorean(): Boolean = Locale.getDefault().language == "ko"

/** "Sat, Nov 21 · 14:00" / "11월 21일 (토) 14:00". */
fun formatMeetupTime(isoUtc: String?): String {
    if (isoUtc.isNullOrBlank()) return ""
    return runCatching {
        val pattern = if (isKorean()) "M월 d일 (E) HH:mm" else "EEE, MMM d · HH:mm"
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

/** The category mark used on chips and badges (Figma shows a small emoji-like icon per category). */
fun categoryEmoji(code: String?): String = when (code) {
    "FOOD_CAFE" -> "\u2615"            // hot beverage
    "STUDY_LANGUAGE" -> "\uD83D\uDCDA" // books
    "HOBBY_CULTURE" -> "\uD83C\uDFA8"  // palette
    "SPORTS_OUTDOOR" -> "\u26BD"        // soccer ball
    "TRAVEL_EXPLORE" -> "\uD83E\uDDED" // compass
    "CAMPUS_LIFE" -> "\uD83C\uDF93"    // graduation cap
    null -> "\uD83C\uDF08"             // rainbow, for "All"
    else -> "\u2728"                    // sparkles
}
