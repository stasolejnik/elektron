package pl.zse.bydgoszcz.elektron.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayPlanRowIdTest {
    @Test fun changedContentGivesNewRowIdSoTheLauncherRedrawsIt() {
        // Ta sama lekcja 3 w innych kolorach (przezroczystość) albo innego dnia (symulacja czasu).
        assertNotEquals(dayPlanRowId(3, 111), dayPlanRowId(3, 222))
        assertEquals(dayPlanRowId(3, 111), dayPlanRowId(3, 111))
    }

    @Test fun rowIdIsNonNegativeAndKeepsTheLessonNumber() {
        for (hash in listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)) {
            val id = dayPlanRowId(8, hash)
            assertTrue(id >= 0)
            assertEquals(8L, id and 0xFF)
        }
        assertNotEquals(dayPlanRowId(1, 5), dayPlanRowId(2, 5))
    }

    /** Po północy ten sam dzień z "jutro" staje się "dziś", a po ukryciu minionych lekcji zmienia się miejsce na notatkę. */
    @Test fun dayLabelAndNumberOfRowsArePartOfTheRow() {
        val lesson = WidgetLesson(3, "matematyka", null, "105", LocalTime.of(9, 50), LocalTime.of(10, 35), false, note = "za ostatnią lekcję")
        val state = WidgetState.Ready("2A", "Jutro", LocalDate.of(2027, 1, 13), listOf(lesson), 0, false, false, null,
            LocalDateTime.of(2027, 1, 13, 0, 0), LocalDateTime.of(2027, 1, 13, 0, 0))
        val now = LocalTime.of(8, 0)
        val base = dayPlanRowHash(state, lesson, 6, now, "paleta", 1f)
        assertEquals(base, dayPlanRowHash(state.copy(), lesson, 6, now, "paleta", 1f))
        assertNotEquals(base, dayPlanRowHash(state.copy(dayLabel = "dziś"), lesson, 6, now, "paleta", 1f))
        assertNotEquals(base, dayPlanRowHash(state, lesson, 3, now, "paleta", 1f))
        assertNotEquals(base, dayPlanRowHash(state, lesson, 6, now, "inna paleta", 1f))
    }
}
