package com.campushangout.android.core.ui

import com.campushangout.android.core.model.Category
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** "Dec 3, 2026, 6:30 PM" / "2026. 12. 3. 오후 6:30" in the phone's time zone. */
fun formatMeetupTime(isoUtc: String?): String {
    if (isoUtc.isNullOrBlank()) return ""
    return runCatching {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(isoUtc))
    }.getOrDefault(isoUtc)
}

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
