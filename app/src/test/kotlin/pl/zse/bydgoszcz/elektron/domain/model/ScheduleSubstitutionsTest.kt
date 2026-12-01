package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Zastępstwa w planach nauczycieli i sal: dopasowanie do lekcji i zajęcia przeniesione do sali. */
class ScheduleSubstitutionsTest {

    private fun sub(cls: String, n: Int, group: Int? = null, room: String = "s. 218") =
        Substitution("$cls|$n|$group", LocalDate.of(2026, 12, 2), n, cls, group, room, null, null, "Anna Nowak")

    @Test fun matchesClassLessonAndGroup() {
        val lesson = ScheduleLesson(3, 3, "wf", listOf("3F gr. 2", "3A gr. 2"), null, null, "Hala5", "s66")
        val subs = listOf(sub("3F", 3, 2), sub("3A", 3), sub("3F", 3, 1), sub("3F", 4, 2), sub("2B", 3), sub("", 3))
        assertEquals(listOf("3F|3|2", "3A|3|null"), ScheduleSubstitutions.forLesson(lesson, subs).map { it.id })
        val whole = ScheduleLesson(3, 5, "matematyka", listOf("1D"), null, null, "111", "s20")
        assertEquals("zastępstwo grupy dotyczy lekcji całego oddziału", 1, ScheduleSubstitutions.forLesson(whole, listOf(sub("1D", 5, 2))).size)
        val noClass = ScheduleLesson(3, 5, "x", emptyList(), null, null, null, null)
        assertEquals(0, ScheduleSubstitutions.forLesson(noClass, listOf(sub("1D", 5))).size)
    }

    @Test fun substitutionMovedIntoTheRoomFillsItsGapOrExtendsTheDay() {
        val bells = (0..9).associateWith { LocalTime.of(7 + it, 0) to LocalTime.of(7 + it, 45) }
        val room = SchoolSchedule("s30", SchoolSchedule.Kind.ROOM, "204 matematyka", null, bells, listOf(
            ScheduleLesson(2, 2, "matematyka", listOf("1A"), "Ab", "n1", null, null),
            ScheduleLesson(2, 6, "matematyka", listOf("2B"), "Ab", "n1", null, null)))
        val rows = room.rows(2, movedIn = setOf(4, 8, 2))
        assertEquals(listOf("L2", "G3-3", "M4", "G5-5", "L6", "G7-7", "M8"), rows.map {
            when (it) {
                is SchoolSchedule.Row.Lessons -> "L${it.number}"
                is SchoolSchedule.Row.Moved -> "M${it.number}"
                is SchoolSchedule.Row.Gap -> "G${it.from}-${it.to}"
            }
        })
        val moved = sub("4H", 4, 2, room = "204")
        assertEquals(1, ScheduleSubstitutions.movedTo("204", listOf(moved, sub("4H", 5, 2, room = "Zajęcia Świetlicowe"))).size)
        assertEquals(0, ScheduleSubstitutions.movedTo("Hala2", listOf(moved)).size)
    }
}
