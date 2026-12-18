package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class SubstitutionRelevanceTest {

    private val day = LocalDate.of(2026, 10, 5)
    private fun lesson(n: Int, from: String, to: String) =
        Lesson("$n", "o3", "1D", day, DayOfWeek.PONIEDZIALEK, n, LocalTime.parse(from), LocalTime.parse(to), emptyList(), null, null)

    @Test
    fun todayFinishedAfterLastLesson() {
        val lessons = listOf(lesson(1, "08:00", "08:45"), lesson(6, "12:35", "13:20"))
        assertFalse(SubstitutionRelevance.todayFinished(lessons, LocalTime.of(13, 0)))
        assertTrue(SubstitutionRelevance.todayFinished(lessons, LocalTime.of(13, 20)))
    }

    @Test
    fun exemptLastLessonStillCountsForSubstitutionsTab() {
        // Zwolnienie z 6. lekcji: informacja ma być w zakładce do końca 6. lekcji.
        val free = Substitution("s", day, 6, "1D", null, "Uczniowie zwolnieni do domu", null, null, "X")
        val lessons = listOf(lesson(1, "08:00", "08:45"), lesson(6, "12:35", "13:20").copy(substitution = free))
        assertFalse(SubstitutionRelevance.todayFinished(lessons, LocalTime.of(13, 0)))
    }

    @Test
    fun noPlanHidesNothing() {
        assertFalse(SubstitutionRelevance.todayFinished(emptyList(), LocalTime.of(23, 0)))
    }

    @Test
    fun entryAssignedInNotesLeavesTheUnassignedPartOfOtherClasses() {
        // 14.12.2026: "Wychowanie fizyczne - Uczniowie przychodzą później", uwagi "5D-j2,5I-j2". Kopie dla 5D i 5I;
        // uczeń 1D nie powinien widzieć wpisu w części "Bez przypisanej klasy".
        val joined = Substitution("j", day, 1, "", null, "Uczniowie przychodzą później", null, "5D-j2,5I-j2", "Jan Nowak", "Wychowanie fizyczne")
        val copies = listOf("5D", "5I").map { joined.copy(id = "j|$it${Substitution.FROM_NOTES_ID_SUFFIX}", classShortName = it) }
        val noNotes = Substitution("k", day, 3, "", null, "Zajęcia Świetlicowe", null, null, "Jan Nowak", "Wychowanie fizyczne")
        val all = listOf(joined, noNotes) + copies
        assertEquals(listOf(noNotes), SubstitutionRelevance.unassignedShown(all, own = emptyList(), possible = emptySet()))
        // Nauczyciel uczy ucznia na tej lekcji ("Możliwe zastępstwo") - zostaje, uwagi mogły pominąć jego klasę.
        assertEquals(listOf(joined, noNotes), SubstitutionRelevance.unassignedShown(all, own = emptyList(), possible = setOf("j")))
        // Klasa z własną kopią z uwag nie widzi wpisu drugi raz, nawet jako możliwego.
        assertEquals(listOf(noNotes), SubstitutionRelevance.unassignedShown(all, own = listOf(copies[0]), possible = setOf("j")))
    }

    @Test
    fun substitutionDisappearsAfterItsLesson() {
        val lessons = listOf(lesson(1, "08:00", "08:45"), lesson(7, "13:40", "14:25"))
        val ends = SubstitutionRelevance.lessonEnds(lessons, day)
        val sub = Substitution("s", day, 7, "1D", 2, "Zajęcia Świetlicowe", null, null, "X")
        assertFalse(SubstitutionRelevance.isOver(sub, LocalDateTime.of(day, LocalTime.of(14, 0)), ends))
        assertTrue(SubstitutionRelevance.isOver(sub, LocalDateTime.of(day, LocalTime.of(14, 25)), ends))
        assertFalse(SubstitutionRelevance.isOver(sub, LocalDateTime.of(day.minusDays(1), LocalTime.of(23, 0)), ends))
        assertTrue(SubstitutionRelevance.isOver(sub, LocalDateTime.of(day.plusDays(1), LocalTime.of(7, 0)), ends))
        // Nieznany numer lekcji - do końca dnia.
        assertFalse(SubstitutionRelevance.isOver(sub.copy(lessonNumber = 9), LocalDateTime.of(day, LocalTime.of(20, 0)), ends))
    }

    @Test fun todaysBellWinsOverAnotherDaysLongerLesson() {
        val today = lesson(1, "07:40", "08:10")
        val tomorrow = lesson(1, "08:00", "08:45").copy(date = day.plusDays(1))
        val ends = SubstitutionRelevance.lessonEnds(listOf(tomorrow, today), day)
        assertEquals(today.timeTo, ends[1])
    }
}
