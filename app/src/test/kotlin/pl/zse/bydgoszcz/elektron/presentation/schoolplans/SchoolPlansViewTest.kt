package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import java.time.LocalDate
import java.time.LocalTime

class SchoolPlansViewTest {
    private fun lesson(day: Int, n: Int, subject: String = "wf", classes: List<String> = listOf("1A gr. 1")) =
        ScheduleLesson(day, n, subject, classes, null, null, "Hala1", "s64")
    private val bells = (0..9).associateWith { LocalTime.of(7 + it, 0) to LocalTime.of(7 + it, 45) }
    private val schedule = SchoolSchedule("n12", SchoolSchedule.Kind.TEACHER, "A.Nowak (Nw)", null, bells, listOf(
        lesson(1, 2), lesson(1, 3), lesson(1, 6), lesson(1, 6, "wf", listOf("2B gr. 2")), lesson(1, 7), lesson(2, 1)))

    @Test fun dayRowsShowGapsBetweenLessonsOnly() {
        val rows = schedule.rows(1)
        assertEquals(listOf("L2", "L3", "G4-5", "L6", "L7"), rows.map {
            when (it) { is SchoolSchedule.Row.Lessons -> "L${it.number}"; is SchoolSchedule.Row.Gap -> "G${it.from}-${it.to}"
                is SchoolSchedule.Row.Moved -> "M${it.number}" } })
        assertEquals("dwie grupy w jednym wierszu", 2, (rows[3] as SchoolSchedule.Row.Lessons).lessons.size)
        assertEquals(emptyList<SchoolSchedule.Row>(), schedule.rows(3))
    }

    @Test fun weekColumnsMergeLessonsAtTheSameTime() {
        val monday = LocalDate.of(2026, 11, 30)
        val week = weekColumns(schedule, monday)
        assertEquals(5, week.size)
        val sixth = week[0].lessons.single { it.number == 6 }
        assertEquals(listOf("wf · 1A gr. 1", "wf · 2B gr. 2"), sixth.groups.map { it.subject })
        assertEquals(LocalTime.of(13, 0), sixth.timeFrom)
        assertEquals(monday.plusDays(1), week[1].date)
    }

    @Test fun targetsSurviveSaving() {
        val t = ScheduleTarget("s65", LocalDate.of(2026, 12, 2), 5)
        assertEquals(t, ScheduleTarget(t.encoded))
        assertNull(ScheduleTarget(ScheduleTarget("n12").encoded).date)
        val seen = t.copy(seen = LocalDate.of(2026, 12, 4))
        assertEquals(seen, ScheduleTarget(seen.encoded))
        assertEquals("n12", ScheduleTarget("n12").id)
    }

    @Test fun roomDescriptionSeparatesItsWords() {
        assertEquals(listOf("Przedsiębiorczość, geografia", "Biologia, EDB", "Zaj. indywidualne", "Sala"),
            listOf("przedsiębiorczość,geografia", "biologia, EDB", "Zaj._indywidualne", null).map(::roomDescription))
    }

    @Test fun searchIgnoresCaseAndPolishLetters() {
        assertEquals("slezak-zolc", searchable("Ślęzak-Żółć"))
        assertEquals("lodz", searchable("ŁÓDŹ"))
        assertEquals(listOf("1 lekcja", "4 lekcje", "7 lekcji", "12 lekcji"), listOf(1, 4, 7, 12).map(::lessonsCount))
    }
}
