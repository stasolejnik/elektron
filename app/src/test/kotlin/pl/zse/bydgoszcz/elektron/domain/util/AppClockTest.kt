package pl.zse.bydgoszcz.elektron.domain.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class AppClockTest {
    @Test fun schoolClockFollowsWarsawAcrossBothTimeChanges() {
        val zone = TimeZone.getDefault()
        val offset = AppClock.offsetMs.value
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            fun checkAt(utc: String, local: String) {
                AppClock.restore(Instant.parse(utc).toEpochMilli() - System.currentTimeMillis())
                assertEquals(LocalDateTime.parse(local), AppClock.now().truncatedTo(ChronoUnit.MINUTES))
            }
            checkAt("2026-03-29T00:30:10Z", "2026-03-29T01:30")
            checkAt("2026-03-29T01:30:10Z", "2026-03-29T03:30")
            checkAt("2026-10-25T00:30:10Z", "2026-10-25T02:30")
            checkAt("2026-10-25T01:30:10Z", "2026-10-25T02:30")
        } finally {
            AppClock.restore(offset)
            TimeZone.setDefault(zone)
        }
    }
}
