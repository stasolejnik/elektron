package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TeacherAliasesTest {
    private val date = LocalDate.of(2026, 12, 21)
    private fun group(subject: String, teacher: String?) =
        LessonGroup(subject, null, null, teacher, "101", null, null, null)
    private val a = group("ang-1/2", "J.Kowalski")
    private val b = group("ang-2/2", "M. Nowak")
    private val lesson = Lesson("id", "o1", "1A", date, DayOfWeek.PONIEDZIALEK, 1, LocalTime.of(8, 0),
        LocalTime.of(8, 45), listOf(a, b), null, null)
    private val aliases = TeacherAliases(mapOf("J. Kowalski" to "Pan Jan", "M. Nowak" to "Pani Maria"))

    @Test fun listFollowsGroupChoicesAndDeduplicatesAcrossTheWeek() {
        val plan = listOf(lesson, lesson.copy(groups = listOf(group("mat", "J. Kowalski"),
            group("wf-j2", "I. Vacat"), group("inf", null), group("rel-1/1", "A. Lis"))))
        val choices = mapOf("ang" to "1/2", "rel" to LessonGroups.NONE)
        assertEquals(listOf("J. Kowalski"), TeacherAliases.teachers(plan, choices))
        assertEquals(listOf("J. Kowalski", "M. Nowak"), TeacherAliases.teachers(plan, choices + ("ang" to "2/2")))
        assertTrue(TeacherAliases.teachers(listOf(lesson), mapOf("ang" to LessonGroups.NONE)).isEmpty())
        assertEquals(3, TeacherAliases.teachers(plan, emptyMap()).size)
    }

    @Test fun substitutionNamesAreForDisplayOnly() {
        val original = Substitution("s", date, 1, "1A", 1, "101", "M.Nowak", null, "Jan Kowalski")
        val shown = aliases.substitution(original)
        assertEquals("Pan Jan", shown.originalTeacher)
        assertEquals("Pani Maria", shown.substituteTeacher)
        assertEquals("s", shown.id)
        assertEquals("Jan Kowalski", original.originalTeacher)
        assertTrue(PossibleSubstitutions.matches(original, a))
        assertFalse(SubstitutionsShare.text(listOf(original)).contains("Pan Jan"))
        assertEquals("Adam Kowalski", aliases.substitution(original.copy(originalTeacher = "Adam Kowalski")).originalTeacher)
        assertEquals("Nowak", aliases.substitution(original.copy(originalTeacher = "Nowak")).originalTeacher)
    }

    @Test fun widgetAndReminderUseTheAliasWithoutChangingThePlan() {
        val filtered = LessonGroups.filter(listOf(lesson), mapOf("ang" to "1/2")).single()
        val display = aliases.lesson(filtered)
        assertEquals("Pan Jan", aliases.teacher(filtered.groups.single()))
        assertEquals("Pan Jan", display.groups.single().teacherFullName)
        assertTrue(LessonReminders.describe(display, emptyMap()).second.contains("Pan Jan"))
        assertFalse(TimetableShare.text(date, listOf(filtered)).contains("Pan Jan"))
        assertEquals("J.Kowalski", filtered.groups.single().teacherFullName)
        assertSame(filtered, TeacherAliases().lesson(filtered))
    }
}
