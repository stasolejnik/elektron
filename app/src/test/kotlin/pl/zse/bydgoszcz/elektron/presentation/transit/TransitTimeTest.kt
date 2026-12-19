package pl.zse.bydgoszcz.elektron.presentation.transit

import pl.zse.bydgoszcz.elektron.data.repository.untilSchoolMidnight
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class TransitTimeTest {
    private fun at(text: String) = ZonedDateTime.parse(text).toInstant().toEpochMilli()
    @Test fun midnightAndOldResultsAreClearlyDatedInWarsawTime() {
        val now = at("2026-10-05T23:50:00+02:00")
        assertEquals("23:55", formatTransitTime(at("2026-10-05T23:55:00+02:00"), now))
        assertEquals("jutro 00:15", formatTransitTime(at("2026-10-06T00:15:00+02:00"), now))
        assertEquals("04.10 22:00", formatTransitTime(at("2026-10-04T22:00:00+02:00"), now))
    }
    @Test fun dstShowsLocalWallClockTime() {
        val now = at("2026-10-25T00:10:00+02:00")
        assertEquals("02:30", formatTransitTime(at("2026-10-25T02:30:00+01:00"), now))
    }

    @Test fun schoolMidnightUsesElapsedTimeAcrossClockChangesAndNewYear() {
        fun minutes(text: String) = untilSchoolMidnight(ZonedDateTime.parse(text).toInstant()).toMinutes()
        assertEquals(23 * 60L, minutes("2026-03-29T00:00:00+01:00"))
        assertEquals(25 * 60L, minutes("2026-10-25T00:00:00+02:00"))
        assertEquals(22 * 60L + 30, minutes("2026-10-25T02:30:00+02:00"))
        assertEquals(21 * 60L + 30, minutes("2026-10-25T02:30:00+01:00"))
        assertEquals(1L, minutes("2026-12-31T23:59:00+01:00"))
    }
}
