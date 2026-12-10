package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** "Możliwe zastępstwo": wpis bez klasy pasujący do lekcji dniem, numerem i nauczycielem. */
class PossibleSubstitutionsTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun group(subject: String, teacher: String?) = LessonGroup(subject, null, null, teacher, "104", null, null, null)

    private fun lesson(number: Int, vararg groups: LessonGroup, subs: List<Substitution> = emptyList()) = Lesson(
        id = "o3|$number", classId = "o3", className = "1D", date = day, dayOfWeek = DayOfWeek.CZWARTEK,
        number = number, timeFrom = LocalTime.of(8, 0), timeTo = LocalTime.of(8, 45),
        groups = groups.toList(), note = null, substitution = subs.firstOrNull(), substitutions = subs
    )

    private fun classless(number: Int, teacher: String, id: String = "s$number", date: LocalDate = day) =
        Substitution(id, date, number, "", null, "Zajęcia Świetlicowe", null, null, teacher, "Wychowanie fizyczne")

    @Test fun classlessEntryWithTheSameTeacherAndLessonIsPossible() {
        val lessons = listOf(lesson(7, group("j.niemiecki-2/2", "I. Kowalska")), lesson(8, group("fizyka", "K. Kołodziejski")))
        val out = PossibleSubstitutions.attach(lessons, listOf(classless(7, "Izabela Kowalska"), classless(8, "Anna Nowak")))
        assertEquals(listOf("s7"), out[0].possibleSubstitutions.map { it.id })
        assertTrue("inny nauczyciel", out[1].possibleSubstitutions.isEmpty())
    }

    @Test fun lessonWithItsOwnSubstitutionAndCopiesFromNotesAreNotPossible() {
        val own = Substitution("x", day, 7, "1D", null, "s. 104", "T. Janka", null, "Izabela Kowalska")
        val fromNotes = Substitution("y" + Substitution.FROM_NOTES_ID_SUFFIX, day, 8, "", null, "Świetlica", null, null, "Anna Nowak")
        val lessons = listOf(lesson(7, group("j.niemiecki", "I. Kowalska"), subs = listOf(own)), lesson(8, group("wf", "A. Nowak")))
        val out = PossibleSubstitutions.attach(lessons, listOf(own, classless(7, "Izabela Kowalska"), fromNotes))
        assertTrue(out.all { it.possibleSubstitutions.isEmpty() })
        // Inny dzień - nie pasuje.
        val other = PossibleSubstitutions.attach(listOf(lesson(8, group("wf", "A. Nowak"))), listOf(classless(8, "Anna Nowak", date = day.plusDays(1))))
        assertTrue(other.single().possibleSubstitutions.isEmpty())
    }

    @Test fun onlyTheTeacherOfTheUsersGroupCounts() {
        // WF w dwóch grupach z różnymi nauczycielami; wpis bez klasy dotyczy nauczyciela grupy 1.
        val wf = lesson(5, group("wf-1/2", "A. Nowak"), group("wf-2/2", "B. Lis"))
        val attached = PossibleSubstitutions.attach(listOf(wf), listOf(classless(5, "Anna Nowak")))
        assertEquals(1, attached.single().possibleSubstitutions.size)
        assertEquals(1, LessonGroups.filter(attached, mapOf("wf" to "1/2")).single().possibleSubstitutions.size)
        assertTrue(LessonGroups.filter(attached, mapOf("wf" to "2/2")).single().possibleSubstitutions.isEmpty())
    }
}
