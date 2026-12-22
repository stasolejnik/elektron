package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.widget.WidgetDataLoader
import pl.zse.bydgoszcz.elektron.widget.WidgetState
import java.time.LocalDate
import java.time.LocalTime

/**
 * Zastępstwo jednej z dwóch grup u ucznia, który nie wybrał grup: wiadomo, której grupy dotyczy, i widać zajęcia obu.
 * Dawniej grupa 1 dostawała "D i NUTK / j.angielski (zastępstwo) · B. Lis · s. 216", choć zmianę miała grupa 2.
 */
class GroupSubstitutionTest {

    private val day = LocalDate.of(2026, 11, 16)
    private val first = LessonGroup("D i NUTK-1/2", "Ko", null, "J. Kowalski", "12", null, null, null)
    private val second = LessonGroup("j.angielski-2/2", "No", null, "A. Nowak", "301", null, null, null)

    private fun replaced(group: Int?, teacher: String? = "B. Lis", room: String = "216", notes: String? = null) =
        Substitution("s$group", day, 3, "1F", group, room, teacher, notes, if (group == 1) "J. Kowalski" else "A. Nowak")

    private fun lesson(vararg subs: Substitution, groups: List<LessonGroup> = listOf(first, second)) =
        Lesson("l3", "o9", "1F", day, DayOfWeek.PONIEDZIALEK, 3, LocalTime.of(9, 50), LocalTime.of(10, 35), groups, null,
            LessonGroups.pickSubstitution(subs.toList(), groups), subs.toList())

    private fun changes(lesson: Lesson) = SubstitutionDisplay.groupSubstitution(lesson)?.changes
    private fun String.plain() = replace(Regex("[\u2060\u00A0]+"), " ").replace(Regex(" +"), " ")

    @Test fun changeOfOneGroupNamesTheGroup() {
        val part = SubstitutionDisplay.groupSubstitution(lesson(replaced(2, notes = "za nieobecny oddział")))!!
        assertEquals(listOf(first, second), part.lesson.groups)
        assertNull(part.lesson.substitution)
        assertEquals("Grupa 2: B. Lis · s. 216 · za nieobecny oddział", part.changes.single().plain())
        assertEquals(listOf("Grupa 1: Zajęcia Świetlicowe"), changes(lesson(replaced(1, teacher = null, room = "Zajęcia Świetlicowe"))))
    }

    @Test fun changeForEveryoneShownStaysAsItWas() {
        assertNull(changes(lesson()))
        assertNull("cała klasa", changes(lesson(replaced(null))))
        assertNull("uczeń wybrał grupę 2", changes(lesson(replaced(2), groups = listOf(second))))
        assertNull("lekcja bez podziału", changes(lesson(replaced(2), groups = listOf(first.copy(subject = "wf")))))
    }

    @Test fun substitutionsOfBothGroupsAreShown() {
        // Strona szkoły z 1.10.2026: 4F i 1H mają na tej samej lekcji osobny wpis dla każdej grupy.
        val both = lesson(replaced(2), replaced(1, teacher = "C. Mak", room = "105"))
        assertEquals(listOf("Grupa 1: C. Mak · s. 105", "Grupa 2: B. Lis · s. 216"), changes(both)!!.map { it.plain() })
        assertEquals(listOf(1), SubstitutionDisplay.otherGroups(both).map { it.groupNumber })
    }

    @Test fun reminderAndLiveNotificationDoNotSendEveryoneToOneRoom() {
        val (what, details) = LessonReminders.describe(lesson(replaced(2)), emptyMap())
        assertEquals("D i NUTK / j.angielski (zastępstwo)", what)
        assertEquals("3. lekcja, 09:50–10:35 · Grupa 2: B. Lis · s. 216", details.plain())

        val live = LiveLesson.content(listOf(lesson(replaced(2))), day.atTime(10, 0))!!
        assertEquals("Teraz: 3. D i NUTK / j.angielski · Grupa 2: B. Lis · s. 216", live.text.plain())
        assertTrue(live.lines.toString(), live.lines.any { it.plain() == "Zastępstwo · Grupa 2: B. Lis · s. 216" })
    }

    @Test fun widgetAndSharedPlanSayWhoseSubstitutionItIs() {
        val widget = (WidgetDataLoader.buildState(listOf(lesson(replaced(2))), day.atTime(10, 0)) as WidgetState.Ready).focus
        assertEquals("D i NUTK / j.angielski", widget.title)
        assertEquals("Grupa 2: B. Lis · s. 216", widget.note?.plain())
        assertNull("każda grupa ma inną salę", widget.room)
        assertTrue(widget.isSubstitution)

        val text = TimetableShare.text(day, listOf(lesson(replaced(2)))).plain()
        assertTrue(text, text.contains("Zmiana: Grupa 2: B. Lis · s. 216"))
        assertFalse(text, text.contains("Zmiana: B. Lis"))
    }

    @Test fun widgetHidesTeacherAndRoomWhenTheyAreTurnedOff() {
        fun note(look: WidgetLook, sub: Substitution = replaced(2, notes = "za nieobecny oddział")) =
            (WidgetDataLoader.buildState(listOf(lesson(sub)), day.atTime(10, 0), look = look) as WidgetState.Ready).focus.note?.plain()
        assertEquals("Grupa 2: zastępstwo · s. 216 · za nieobecny oddział", note(WidgetLook(showTeacher = false)))
        assertEquals("Grupa 2: B. Lis · za nieobecny oddział", note(WidgetLook(showRoom = false)))
        assertEquals("Grupa 2: zastępstwo · za nieobecny oddział", note(WidgetLook(showTeacher = false, showRoom = false)))
        // Informacja szkoły to nie sala ani nauczyciel - zostaje.
        assertEquals("Grupa 1: Zajęcia Świetlicowe",
            note(WidgetLook(showTeacher = false, showRoom = false), replaced(1, teacher = null, room = "Zajęcia Świetlicowe")))
    }

    private fun released(group: Int) = Substitution("z$group", day, 3, "1F", group, "Uczniowie zwolnieni do domu", null, null, "J. Kowalski")

    @Test fun separateReleasesOfAllGroupsAreNotAChangeOfOneGroup() {
        val everyone = lesson(released(1), released(2))
        assertNull(changes(everyone))
        assertNull("kafelek tygodnia bez \"gr. 1\"", SubstitutionDisplay.changedGroup(everyone))
        assertEquals(emptyList<Substitution>(), SubstitutionDisplay.otherGroups(everyone))
        val text = TimetableShare.text(day, listOf(everyone))
        assertTrue(text, text.contains("Zmiana: Uczniowie zwolnieni do domu"))
    }

    @Test fun dayRowMentionsTheReleasedGroupNextToASubstitution() {
        // Wiersz dnia i szczegóły biorą główne zastępstwo i pozostałe grupy, w dowolnej kolejności wpisów.
        for (l in listOf(lesson(replaced(1), released(2)), lesson(released(2), replaced(1)))) {
            val shown = listOf(l.substitution!!) + SubstitutionDisplay.otherGroups(l)
            assertEquals(setOf(1, 2), shown.map { it.groupNumber }.toSet())
            assertTrue(shown.map(SubstitutionDisplay::groupChange).contains("Grupa 2: Uczniowie zwolnieni do domu"))
        }
    }

    @Test fun releasedGroupAndSubstitutionOfTheOtherTwo() {
        val groups = (1..3).map { LessonGroup("prakt-$it/3", "N$it", null, "N. Nr$it", "W$it", null, null, null) }
        val released = Substitution("z", day, 3, "1F", 1, "Uczniowie zwolnieni do domu", null, null, "N. Nr1")
        val (_, details) = LessonReminders.describe(lesson(released, replaced(2), groups = groups), emptyMap())
        assertEquals("3. lekcja, 09:50–10:35 · Grupa 2: B. Lis · s. 216 · Grupa 1 nie ma zajęć", details.plain())
    }
}
