package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SchoolCalendarTest {

    @Test fun christmasBreakStartsEarlierWhenDecember22IsMonday() {
        assertEquals("Zimowa przerwa świąteczna", SchoolCalendar.dayOff(d(2031, 12, 22)))
        assertNull(SchoolCalendar.dayOff(d(2026, 12, 22)))
    }

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun easterDates() {
        assertEquals(d(2026, 4, 5), SchoolCalendar.easter(2026))
        assertEquals(d(2027, 3, 28), SchoolCalendar.easter(2027))
        assertEquals(d(2028, 4, 16), SchoolCalendar.easter(2028))
    }

    @Test fun schoolYear2026Of2027MatchesTheMinistryCalendar() {
        assertNull(SchoolCalendar.dayOff(d(2026, 11, 1)))                      // niedziela - weekend
        assertEquals("Wszystkich Świętych", SchoolCalendar.dayOff(d(2027, 11, 1)))
        assertEquals("Święto Niepodległości", SchoolCalendar.dayOff(d(2026, 11, 11)))
        assertNull(SchoolCalendar.dayOff(d(2026, 11, 10)))
        assertNull(SchoolCalendar.dayOff(d(2026, 12, 22)))           // ostatni dzień zajęć przed przerwą
        assertEquals("Zimowa przerwa świąteczna", SchoolCalendar.dayOff(d(2026, 12, 23)))
        assertEquals("Wigilia", SchoolCalendar.dayOff(d(2026, 12, 24)))
        assertEquals("Boże Narodzenie", SchoolCalendar.dayOff(d(2026, 12, 25)))
        assertEquals("Nowy Rok", SchoolCalendar.dayOff(d(2027, 1, 1)))
        assertNull(SchoolCalendar.dayOff(d(2027, 1, 4)))
        assertEquals("Trzech Króli", SchoolCalendar.dayOff(d(2027, 1, 6)))
        // Ferie w kujawsko-pomorskim 15-28.02.2027 (gov.pl).
        assertNull(SchoolCalendar.dayOff(d(2027, 2, 12)))
        assertEquals("Ferie zimowe", SchoolCalendar.dayOff(d(2027, 2, 15)))
        assertEquals("Ferie zimowe", SchoolCalendar.dayOff(d(2027, 2, 26)))
        assertNull(SchoolCalendar.dayOff(d(2027, 3, 1)))
        // Wiosenna przerwa 25-30.03.2027.
        assertNull(SchoolCalendar.dayOff(d(2027, 3, 24)))
        assertEquals("Wiosenna przerwa świąteczna", SchoolCalendar.dayOff(d(2027, 3, 25)))
        assertEquals("Wiosenna przerwa świąteczna", SchoolCalendar.dayOff(d(2027, 3, 30)))
        assertNull(SchoolCalendar.dayOff(d(2027, 3, 31)))
        assertEquals("Święto Konstytucji 3 Maja", SchoolCalendar.dayOff(d(2027, 5, 3)))
        assertEquals("Boże Ciało", SchoolCalendar.dayOff(d(2027, 5, 27)))
        // Koniec zajęć 25.06.2027, wakacje do 31.08, rok szkolny 2027/28 od środy 1.09.
        assertNull(SchoolCalendar.dayOff(d(2027, 6, 25)))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2027, 6, 28)))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2027, 8, 31)))
        assertNull(SchoolCalendar.dayOff(d(2027, 9, 1)))
        // Weekendy nie są "dniem wolnym" (planu na nie i tak nie ma).
        assertNull(SchoolCalendar.dayOff(d(2027, 2, 13)))
    }

    @Test fun winterBreak2027To2028() {
        // gov.pl: kujawsko-pomorskie 17-30 stycznia 2028.
        assertNull(SchoolCalendar.dayOff(d(2028, 1, 14)))
        assertEquals("Ferie zimowe", SchoolCalendar.dayOff(d(2028, 1, 17)))
        assertEquals("Ferie zimowe", SchoolCalendar.dayOff(d(2028, 1, 28)))
        assertNull(SchoolCalendar.dayOff(d(2028, 1, 31)))
    }

    @Test fun lessonsEndOnTheFridayAfterTwentiethOfJune() {
        assertEquals(d(2024, 6, 21), SchoolCalendar.schoolYearEnd(2024))
        assertEquals(d(2025, 6, 27), SchoolCalendar.schoolYearEnd(2025))   // 20.06.2025 to piątek - następny
        assertEquals(d(2027, 6, 25), SchoolCalendar.schoolYearEnd(2027))
        // 2028: piątek po 20 czerwca to 23.06, a nie ostatni piątek czerwca (30.06).
        assertEquals(d(2028, 6, 23), SchoolCalendar.schoolYearEnd(2028))
        assertNull(SchoolCalendar.dayOff(d(2028, 6, 23)))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2028, 6, 26)))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2028, 6, 30)))
        // 2030: Boże Ciało w czwartek 20.06 - zajęcia kończą się w środę 19.06.
        assertEquals(d(2030, 6, 19), SchoolCalendar.schoolYearEnd(2030))
        assertNull(SchoolCalendar.dayOff(d(2030, 6, 19)))
        assertEquals("Boże Ciało", SchoolCalendar.dayOff(d(2030, 6, 20)))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2030, 6, 21)))
    }

    @Test fun schoolYearStartsOnMondayWhenFirstSeptemberIsFridayOrSaturday() {
        assertEquals(d(2028, 9, 4), SchoolCalendar.schoolYearStart(2028))   // 1.09.2028 - piątek
        assertEquals(d(2026, 9, 1), SchoolCalendar.schoolYearStart(2026))
        assertEquals("Wakacje", SchoolCalendar.dayOff(d(2028, 9, 1)))
    }

    /** Maturzyści (klasy piąte) kończą zajęcia w ostatni piątek kwietnia; inne klasy uczą się dalej. */
    @Test fun finalClassesEndOnTheLastFridayOfApril() {
        assertEquals(d(2027, 4, 30), SchoolCalendar.finalYearEnd(2027))
        assertEquals(d(2028, 4, 28), SchoolCalendar.finalYearEnd(2028))
        val before = SchoolCalendar.enabled
        SchoolCalendar.enabled = true
        try {
            fun lesson(className: String, date: LocalDate) = Lesson("x", "o3", className, date, DayOfWeek.WTOREK, 1,
                LocalTime.of(8, 0), LocalTime.of(8, 45), emptyList(), null, null)
            assertTrue(SubstitutionDisplay.takesPlace(lesson("5D", d(2027, 4, 29))))
            assertFalse(SubstitutionDisplay.takesPlace(lesson("5D", d(2027, 5, 4))))
            assertTrue(SubstitutionDisplay.takesPlace(lesson("4D", d(2027, 5, 4))))
            assertTrue(SubstitutionDisplay.takesPlace(lesson("5D", d(2027, 9, 7))))
        } finally { SchoolCalendar.enabled = before }
    }

    /** Ferie ustala MEN co roku - test zaczyna padać, gdy w tabeli brakuje terminu na bieżący rok szkolny. */
    @Test fun winterBreakIsKnownForTheCurrentSchoolYear() {
        val today = LocalDate.now()
        val startYear = if (today.monthValue >= 9) today.year else today.year - 1
        assertTrue("Dopisz ferie zimowe $startYear/${startYear + 1} do SchoolCalendar.WINTER_BREAKS",
            SchoolCalendar.hasWinterBreak(startYear))
    }

    @Test fun lessonsOnDaysOffDoNotTakePlace() {
        val before = SchoolCalendar.enabled
        SchoolCalendar.enabled = true
        try {
            fun lesson(date: LocalDate) = Lesson("x", "o3", "1D", date, DayOfWeek.SRODA, 1, LocalTime.of(8, 0), LocalTime.of(8, 45),
                emptyList(), null, null)
            assertFalse(SubstitutionDisplay.takesPlace(lesson(d(2026, 11, 11))))
            assertTrue(SubstitutionDisplay.takesPlace(lesson(d(2026, 11, 12))))
            // Na 11.11 nie ma powiadomienia na żywo ani "do końca lekcji".
            val day = d(2026, 11, 11)
            assertNull(LiveLesson.content(listOf(lesson(day)), day.atTime(8, 10)))
            assertNull(SchoolDayEnd.of(listOf(lesson(day)), day.atTime(8, 10)))
        } finally { SchoolCalendar.enabled = before }
    }

    /** Art. 74 Karty Nauczyciela: 14 października jest dniem wolnym od zajęć lekcyjnych (nie świętem ustawowym). */
    @Test fun nationalEducationDayHasNoLessons() {
        assertEquals("Dzień Edukacji Narodowej", SchoolCalendar.dayOff(d(2026, 10, 14)))
        assertEquals("Dzień Edukacji Narodowej", SchoolCalendar.dayOff(d(2027, 10, 14)))
        assertNull(SchoolCalendar.holiday(d(2026, 10, 14)))
        assertNull(SchoolCalendar.dayOff(d(2026, 10, 13)))
        assertNull(SchoolCalendar.dayOff(d(2026, 10, 15)))
        assertNull(SchoolCalendar.dayOff(d(2028, 10, 14)))           // sobota - weekend
    }
}
