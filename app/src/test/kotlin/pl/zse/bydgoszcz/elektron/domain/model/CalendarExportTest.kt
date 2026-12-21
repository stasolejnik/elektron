package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.presentation.timetable.lessons
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class CalendarExportTest {

    private val calendarWasEnabled = SchoolCalendar.enabled

    @After fun restore() { SchoolCalendar.enabled = calendarWasEnabled }

    private fun lesson(date: LocalDate, number: Int, from: String, to: String, vararg groups: LessonGroup, sub: Substitution? = null) = Lesson(
        id = "o3|${date.toEpochDay()}|$number", classId = "o3", className = "1D PBŚ", date = date,
        dayOfWeek = DayOfWeek.fromIso(date.dayOfWeek.value)!!, number = number,
        timeFrom = LocalTime.parse(from), timeTo = LocalTime.parse(to), groups = groups.toList(),
        note = "notatka", substitution = sub
    )

    private fun group(subject: String, room: String? = null, teacher: String? = null) =
        LessonGroup(subject, null, null, teacher, room, null, null, null)

    private val monday = LocalDate.of(2026, 11, 30)

    @Test fun hiddenSlotIsSkippedOnlyOnItsOwnDate() {
        val first = lesson(monday, 1, "08:00", "08:45", group("mat")).copy(hidden = true)
        val second = lesson(monday, 2, "08:55", "09:40", group("wf"))
        val next = monday.plusWeeks(1)
        val result = CalendarExport.project(listOf(first, second), listOf(monday, next))
        assertEquals(listOf(monday to 2, next to 1, next to 2), result.map { it.date to it.number })
        assertFalse(result.any { it.hidden })
    }

    @Test fun storedWeeksComeFromTheDatabaseAndLaterOnesRepeatTheLastStoredWeek() {
        val sub = Substitution("x", monday, 2, "1D", null, "s. 218", null, null, "Anna Nowak", null)
        val stored = listOf(
            lesson(monday, 2, "08:55", "09:40", group("matematyka", "111"), sub = sub),
            lesson(monday.plusDays(1), 3, "09:50", "10:35", group("fizyka", "211")),
            // Ostatni zapisany tydzień - inny plan w poniedziałek (szkoła zmieniła plan).
            lesson(monday.plusWeeks(1), 1, "08:00", "08:45", group("historia", "107"))
        )
        val days = listOf(monday, monday.plusDays(1), monday.plusWeeks(1), monday.plusWeeks(2), monday.plusWeeks(2).plusDays(1))
        val projected = CalendarExport.project(stored, days)

        assertEquals(listOf(
            monday to "matematyka", monday.plusDays(1) to "fizyka", monday.plusWeeks(1) to "historia",
            monday.plusWeeks(2) to "historia"
        ), projected.map { it.date to it.groups.single().subject })
        // Wtorek tygodnia, którego nie ma w bazie: ostatni zapisany tydzień nie ma lekcji we wtorek.
        assertTrue(projected.none { it.date == monday.plusWeeks(2).plusDays(1) })
        assertTrue("bez zastępstw i notatek", projected.all { it.substitution == null && it.substitutions.isEmpty() && it.note == null })
        assertEquals("o3|${monday.plusWeeks(2).toEpochDay()}|1", projected.last().id)
    }

    @Test fun missingWeeksDoNotBorrowLessonsFromTheFuture() {
        val old = lesson(monday, 1, "08:00", "08:45", group("mat")).copy(personalDayOff = true)
        val new = lesson(monday.plusWeeks(2), 2, "09:00", "09:45", group("wf"))
        val result = CalendarExport.project(listOf(new, old), (-1L..3L).map { monday.plusWeeks(it) })
        assertEquals(listOf(1, 1, 2, 2), result.map { it.number })
        assertEquals(monday, result.first().date)
        assertFalse(result.any { it.personalDayOff })
        assertTrue(CalendarExport.project(listOf(new), listOf(monday)).isEmpty())
    }

    @Test fun schoolDaysSkipWeekendsHolidaysAndBreaks() {
        SchoolCalendar.enabled = true
        val days = CalendarExport.schoolDays(LocalDate.of(2026, 12, 21), LocalDate.of(2027, 1, 8), "1D")
        assertEquals(listOf(
            LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 22),
            LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 7), LocalDate.of(2027, 1, 8)
        ), days)
    }

    @Test fun rangesEndOnFridayAfterFourWeeksAndOnTheLastSchoolDay() {
        val saturday = LocalDate.of(2026, 12, 5)
        assertEquals(LocalDate.of(2026, 12, 7), CalendarExport.startDate(saturday))
        assertEquals(LocalDate.of(2026, 12, 11), CalendarExport.endDate(CalendarExport.Range.WEEK, saturday, "1D"))
        assertEquals(LocalDate.of(2027, 1, 1), CalendarExport.endDate(CalendarExport.Range.FOUR_WEEKS, saturday, "1D"))
        assertEquals(SchoolCalendar.schoolYearEnd(2027), CalendarExport.endDate(CalendarExport.Range.SCHOOL_YEAR, saturday, "1D"))
        // Maturzyści kończą w ostatni piątek kwietnia.
        assertEquals(SchoolCalendar.finalYearEnd(2027), CalendarExport.endDate(CalendarExport.Range.SCHOOL_YEAR, saturday, "5A Tel"))
        // W wakacje - do końca następnego roku szkolnego.
        assertEquals(SchoolCalendar.schoolYearEnd(2028), CalendarExport.endDate(CalendarExport.Range.SCHOOL_YEAR, LocalDate.of(2027, 7, 12), "1D"))
    }

    @Test fun eventsUseGroupsRoomsTeachersAndSchoolTimeInUtc() {
        val winter = lesson(monday, 2, "08:55", "09:40", group("matematyka", "111", "M.Kucharska"))
        val split = lesson(LocalDate.of(2027, 5, 10), 5, "11:40", "12:25",
            group("j.angielski-1/2", "202", "A.Kowalska"), group("j.angielski-2/2", "203", "B.Nowak"))
        val styles = mapOf("matematyka" to SubjectStyle(name = "Matma"))
        val (a, b) = CalendarExport.events(listOf(winter, split), styles)

        assertEquals("Matma", a.summary)
        assertEquals("s. 111", a.location)
        assertEquals(Instant.parse("2026-11-30T07:55:00Z"), a.start)  // CET, UTC+1
        assertEquals(Instant.parse("2027-05-10T09:40:00Z"), b.start)  // CEST, UTC+2
        assertEquals("1D-20261130-2@elektron.zse.bydgoszcz.pl", a.uid)
        assertTrue(a.description, a.description.startsWith("Lekcja 2, 08:55-09:40 · klasa 1D\ns. 111 · M. Kucharska"))
        assertTrue(a.description.endsWith("bez zastępstw."))
        assertEquals("s. 202, s. 203", b.location)
        assertEquals(2, b.summary.split(" / ").size)
    }

    @Test fun icsHasCrlfFoldedLinesEscapedTextAndOptionalReminder() {
        val longNote = lesson(monday, 1, "08:00", "08:45",
            group("Pracownia urządzeń techniki komputerowej; zajęcia, część praktyczna", "308", "Ż.Źdźbło-Ślęzak"))
        val events = CalendarExport.events(listOf(longNote))
        val now = Instant.parse("2026-11-30T21:00:00Z")
        val ics = CalendarExport.ics(events, "Plan lekcji 1D", now, reminderMinutes = 10)

        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
        assertFalse("same CRLF", ics.replace("\r\n", "").contains('\n'))
        ics.split("\r\n").forEach { assertTrue(it, it.toByteArray(Charsets.UTF_8).size <= 75) }
        val unfolded = ics.replace("\r\n ", "")
        assertTrue(unfolded.contains("SUMMARY:Pracownia urządzeń techniki komputerowej\\; zajęcia\\, część praktyczna\r\n"))
        assertTrue(unfolded.contains("DTSTART:20261130T070000Z\r\nDTEND:20261130T074500Z\r\n"))
        assertTrue(unfolded.contains("DTSTAMP:20261130T210000Z"))
        assertTrue(unfolded.contains("DESCRIPTION:Lekcja 1\\, 08:00-08:45 · klasa 1D\\ns. 308 · Ż. Źdźbło-Ślęzak\\n"))
        assertTrue(unfolded.contains("BEGIN:VALARM\r\nACTION:DISPLAY\r\n"))
        assertTrue(unfolded.contains("TRIGGER:-PT10M\r\n"))
        assertFalse(CalendarExport.ics(events, "Plan", now, null).contains("VALARM"))
    }

    @Test fun foldingNeverSplitsMultibyteCharacters() {
        val line = "SUMMARY:" + "ż".repeat(100)
        val folded = CalendarExport.fold(line)
        folded.split("\r\n").forEach { part ->
            assertTrue(part.toByteArray(Charsets.UTF_8).size <= 75)
            assertFalse(part.contains('�'))
        }
        assertEquals(line, folded.replace("\r\n ", ""))
        assertEquals("krótka", CalendarExport.fold("krótka"))
    }

    @Test fun noStoredPlanGivesNoLessons() {
        assertTrue(CalendarExport.project(emptyList(), listOf(monday)).isEmpty())
        assertNull(CalendarExport.events(emptyList()).firstOrNull())
    }

    @Test fun polishLessonCounts() {
        assertEquals(listOf("1 lekcja", "3 lekcje", "5 lekcji", "12 lekcji", "22 lekcje", "112 lekcji", "0 lekcji"),
            listOf(1, 3, 5, 12, 22, 112, 0).map(::lessons))
    }
}
