package com.campushangout.server.common.persistence

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Stores an [Instant] in a plain `TIMESTAMP` column as UTC wall-clock time.
 * Keeps the database independent of the server's time zone (KST on a Korean PC, UTC in the cloud).
 *
 * Use on entity fields: `@Convert(converter = UtcInstantConverter::class)`
 */
@Converter
class UtcInstantConverter : AttributeConverter<Instant, LocalDateTime> {

    override fun convertToDatabaseColumn(attribute: Instant?): LocalDateTime? =
        attribute?.let { LocalDateTime.ofInstant(it, ZoneOffset.UTC) }

    override fun convertToEntityAttribute(dbData: LocalDateTime?): Instant? =
        dbData?.toInstant(ZoneOffset.UTC)
}
