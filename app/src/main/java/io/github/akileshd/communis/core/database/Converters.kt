package io.github.akileshd.communis.core.database

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate

/** Dates as epoch values (ARCHITECTURE.md -> Data model). Instants keep millisecond precision. */
class Converters {
    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    /** `experiencedOn` is a local date with no zone. */
    @TypeConverter
    fun localDateToEpochDay(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)
}
