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

/** Zwolnienie jednej grupy: przypomnienie, powiadomienie na żywo, widżet i udostępniany plan mówią o lekcji pozostałych. */
class GroupReleaseTest {

    private val day = LocalDate.of(2026, 10, 5)
    private val first = LessonGroup("inf-1/2", "Ko", null, "J.Kowalski", "12", null, null, null)
    private val second = LessonGroup("ang-2/2", "No", null, "A.Nowak", "301", null, null, null)

    private fun released(group: Int?, info: String = "Uczniowie zwolnieni do domu") =
        Substitution("z$group", day, 3, "1D", group, info, null, null, "J.Kowalski")

    private fun lesson(vararg subs: Substitution, groups: List<LessonGroup> = listOf(first, second)) =
        Lesson("l3", "o3", "1D", day, DayOfWeek.PONIEDZIALEK, 3, LocalTime.of(9, 50), LocalTime.of(10, 35), groups, null,
            LessonGroups.pickSubstitution(subs.toList(), groups), subs.toList())

    @Test fun otherGroupsKeepTheirLessonAndTheLabelSaysWhoIsFree() {
        val release = SubstitutionDisplay.groupRelease(lesson(released(1)))!!
        assertEquals(listOf(second), release.lesson.groups)
        assertNull(release.lesson.substitution)
        assertEquals("Grupa 1 nie ma zajęć", release.label)
        assertEquals("Grupa 1 nie ma zajęć (Uczniowie zwolnieni do domu)", release.description)
        // Zwolniona druga grupa - zostaje przedmiot pierwszej.
        assertEquals(listOf(first), SubstitutionDisplay.groupRelease(lesson(released(2)))!!.lesson.groups)
    }

    @Test fun releaseOfEveryoneAndOrdinarySubstitutionsStayAsTheyWere() {
        assertNull(SubstitutionDisplay.groupRelease(lesson()))
        assertNull(SubstitutionDisplay.groupRelease(lesson(released(null))))
        assertNull(SubstitutionDisplay.groupRelease(lesson(released(1), released(2))))
        assertNull(SubstitutionDisplay.groupRelease(lesson(released(1), groups = listOf(first))))
        assertNull(SubstitutionDisplay.groupRelease(lesson(released(1).copy(roomOrInfo = "216", substituteTeacher = "B.Lis"))))
    }

    @Test fun twoOfThreeGroupsAreNamedTogether() {
        val groups = (1..3).map { LessonGroup("prakt-$it/3", "N$it", null, null, "W$it", null, null, null) }
        val release = SubstitutionDisplay.groupRelease(lesson(released(2), released(1), groups = groups))!!
        assertEquals("Grupy 1 i 2 nie mają zajęć", release.label)
        assertEquals(listOf(groups[2]), release.lesson.groups)
    }

    @Test fun reminderNamesTheLessonThatTakesPlace() {
        val (what, details) = LessonReminders.describe(lesson(released(1)), emptyMap())
        assertEquals("ang", what)
        assertTrue(details, details.contains("A.Nowak") && details.endsWith("Grupa 1 nie ma zajęć"))
        assertFalse(details, details.contains("zwolnieni"))
    }

    @Test fun substitutionOfTheOtherGroupIsNotLostWhateverTheOrder() {
        val replaced = Substitution("s2", day, 3, "1D", 2, "216", "B.Lis", null, "A.Nowak")
        for (l in listOf(lesson(released(1), replaced), lesson(replaced, released(1)))) {
            val (what, details) = LessonReminders.describe(TeacherAliases(mapOf("B. Lis" to "Pani od angielskiego")).lesson(l), emptyMap())
            assertEquals("ang (zastępstwo)", what)
            assertTrue(details, details.contains("Pani od angielskiego") && details.endsWith("Grupa 1 nie ma zajęć"))
        }
    }

    @Test fun liveNotificationAndWidgetShowTheOtherGroup() {
        val live = LiveLesson.content(listOf(lesson(released(1))), day.atTime(10, 0))!!
        assertTrue(live.text, live.text.startsWith("Teraz: 3. ang · ") && live.text.endsWith("Grupa 1 nie ma zajęć"))
        assertTrue(live.lines.contains("Grupa 1 nie ma zajęć"))
        assertFalse(live.lines.any { "zwolnieni" in it || "inf" in it })

        val widget = (WidgetDataLoader.buildState(listOf(lesson(released(1))), day.atTime(10, 0)) as WidgetState.Ready).focus
        assertEquals("ang", widget.title)
        assertEquals("301", widget.room)
        assertEquals("Grupa 1 nie ma zajęć", widget.note)
        assertTrue("kolor zastępstwa", widget.isSubstitution)
    }

    @Test fun sharedPlanSaysWhichGroupIsFree() {
        val text = TimetableShare.text(day, listOf(lesson(released(1))))
        assertTrue(text, text.contains("Zmiana: Grupa 1 nie ma zajęć (Uczniowie zwolnieni do domu)"))
        assertFalse(text, text.contains("Zmiana: Uczniowie"))
    }
}
