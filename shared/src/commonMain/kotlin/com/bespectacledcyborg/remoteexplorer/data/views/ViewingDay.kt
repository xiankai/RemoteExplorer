package com.bespectacledcyborg.remoteexplorer.data.views

import com.bespectacledcyborg.remoteexplorer.data.db.DEFAULT_VIEWING_DAY_ZONE
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The viewing day [epochMillis] falls on, as an epoch day number (#76, decision 8).
 *
 * The order matters. Convert to the zone **first**, then subtract the boundary, then take the
 * date. With a noon boundary in JST, 2026-09-30 23:00 and 2026-10-01 02:00 both land on
 * 2026-09-30, and the next day starts at 2026-10-01 12:00. Subtracting in UTC and converting
 * afterwards would put the boundary in the wrong place for any zone with an offset.
 *
 * In a zone with DST, a boundary inside the transition can bucket a view either side of it.
 * `Asia/Tokyo` has no DST, so the default is unaffected.
 */
fun viewingDay(epochMillis: Long, zone: TimeZone, startMinutes: Int): Long {
    val wallClock = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone).toInstant(TimeZone.UTC)
    return (wallClock - startMinutes.minutes).toLocalDateTime(TimeZone.UTC).date.toEpochDays()
}

/** The stored zone, or the default when what is stored does not name one. */
fun viewingZone(id: String?): TimeZone =
    try {
        TimeZone.of(id ?: DEFAULT_VIEWING_DAY_ZONE)
    } catch (e: IllegalTimeZoneException) {
        TimeZone.of(DEFAULT_VIEWING_DAY_ZONE)
    }
