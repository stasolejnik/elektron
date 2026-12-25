package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TimetableShareTest {
    private val day = LocalDate.of(2026, 10, 5)
    private fun lesson(n: Int) = Lesson("l$n", "o3", "1D", day, DayOfWeek.PONIEDZIALEK,
        n, LocalTime.of(8, 0), LocalTime.of(8, 45),
        listOf(LessonGroup("ang-1/2", "Ko", null, "Jan Kowalski", "211", null, null, null)), null, null)

    @Test fun usesChosenDayCustomNamesGroupsAndChanges() {
        val changed = lesson(2).copy(substitution = Substitution("s", day, 2, "1D", 1,
            "Uczniowie zwolnieni", null, "Do domu", "Jan Kowalski"))
        val text = TimetableShare.text(day, listOf(changed, lesson(1), lesson(3).copy(date = day.plusDays(1))),
            mapOf("ang" to SubjectStyle(name = "Angielski")))
        assertTrue(text.contains("1D"))
        assertTrue(text.contains("05.10.2026"))
        assertTrue(text.contains("Angielski"))
        assertTrue(text.contains(LessonGroups.displayLabel("1/2")))
        assertTrue(text.contains("s. 211"))
        assertTrue(text.contains("Uczniowie zwolnieni"))
        assertTrue(text.contains("Do domu"))
        assertTrue(text.indexOf("1. 08:00") < text.indexOf("2. 08:00"))
        assertFalse(text.contains("3. 08:00"))
    }

    @Test fun emptyDayDoesNotClaimSchoolHasNoLessons() {
        assertTrue(TimetableShare.text(day, emptyList()).contains("Brak zapisanych lekcji"))
    }
    @Test fun dayHasNoAppFooter() {
        val text = TimetableShare.text(day, listOf(lesson(1)))
        assertFalse(text.contains("Udostępniono z eLektrona"))
        assertFalse(text.contains("Dane według zapisanego planu"))
    }

    @Test fun weekIncludesFiveSchoolDaysInOrderWithChangesAndNoFooter() {
        val tuesday = lesson(2).copy(date = day.plusDays(1))
        val friday = lesson(4).copy(date = day.plusDays(4), substitution = Substitution("s", day.plusDays(4),
            4, "1D", null, "Uczniowie zwolnieni", null, null, "Jan Kowalski"))
        val outside = lesson(9).copy(date = day.plusWeeks(1))
        val text = TimetableShare.weekText(day.plusDays(2), listOf(friday, outside, tuesday, lesson(1)))
        assertTrue(text.contains("05.10.2026-09.10.2026"))
        assertTrue(text.contains("wtorek, 06.10.2026"))
        assertTrue(text.contains("środa, 07.10.2026"))
        assertTrue(text.contains("piątek, 09.10.2026"))
        assertTrue(text.contains("Uczniowie zwolnieni"))
        assertTrue(text.indexOf("1. 08:00") < text.indexOf("2. 08:00"))
        assertFalse(text.contains("9. 08:00"))
        assertFalse(text.contains("Udostępniono"))
        assertFalse(text.contains("Dane według"))
    }

    @Test fun hiddenAndSuspendedLessonsNeverLeakIntoTheSharedDayOrWeek() {
        val plan = ShortenedLessons.apply(listOf(lesson(1), lesson(2).copy(hidden = true), lesson(3)),
            mapOf(day to "Zajęcia odwołane od 3. lekcji."))
        for (text in listOf(TimetableShare.text(day, plan), TimetableShare.weekText(day, plan))) {
            assertTrue(text.contains("1. 08:00"))
            assertFalse(text.contains("2. 08:00"))
            assertTrue(text.contains("3. Zajęcia zawieszone"))
            assertFalse(text.contains("3. 08:00"))
        }
        val personal = TimetableShare.text(day, listOf(lesson(1).copy(personalDayOff = true)))
        assertTrue(personal.contains("Dzień wolny"))
        assertFalse(personal.contains("08:00"))
    }

    /** Godziny dnia skróconego bez słowa wyjaśnienia wyglądały w wysłanym planie na zwykłe godziny lekcji. */
    @Test fun shortenedDaySaysSoInTheSharedDayAndWeek() {
        fun plan(notice: String) = ShortenedLessons.apply(listOf(lesson(1), lesson(2)), mapOf(day to notice))
        val shortened = plan("Lekcje skrócone do 30 minut.")
        for (text in listOf(TimetableShare.text(day, shortened), TimetableShare.weekText(day, shortened))) {
            assertTrue(text, text.contains("Skrócone lekcje\nGodziny według rozkładu zajęć skróconych z informacji szkoły.\n\n1. 07:40-08:10"))
            assertEquals("raz na dzień", 1, Regex("Skrócone lekcje").findAll(text).count())
        }
        // Nieznane godziny: zwykłe z planu i ostrzeżenie, jak na ekranie Plan.
        val unknown = TimetableShare.text(day, plan("Lekcje skrócone do 20 minut."))
        assertTrue(unknown, unknown.contains("poniżej zwykłe godziny") && unknown.contains("1. 08:00-08:45"))
        assertFalse(TimetableShare.text(day, listOf(lesson(1))).contains("krócon"))
        assertFalse("same zawieszone lekcje mają opis przy sobie",
            TimetableShare.text(day, plan("Zajęcia odwołane od 2. lekcji.")).contains("Zajęcia zawieszone\nOd"))
    }
}
