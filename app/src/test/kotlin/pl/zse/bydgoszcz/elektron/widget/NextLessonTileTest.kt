package pl.zse.bydgoszcz.elektron.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import java.time.LocalDate
import java.time.LocalTime

/** Napisy kafelka w szybkich ustawieniach: to samo, co mówi widżet i strona główna. */
class NextLessonTileTest {
    private val day = LocalDate.of(2026, 10, 5)
    private fun group(subject: String, teacher: String, room: String) = LessonGroup(subject, "Ko", null, teacher, room, null, null, null)
    private fun sub(group: Int?, info: String, teacher: String? = null, notes: String? = null) =
        Substitution("s$group", day, 3, "1A", group, info, teacher, notes, "Jan Kowalski")
    private fun lesson(groups: List<LessonGroup>, vararg subs: Substitution) = Lesson("l3", "o3", "1A", day, DayOfWeek.PONIEDZIALEK, 3,
        LocalTime.of(9, 50), LocalTime.of(10, 35), groups, null, subs.firstOrNull(), subs.toList())
    private fun texts(lesson: Lesson, time: String): Pair<String, String> {
        val now = LocalTime.parse(time)
        val (title, sub) = tileTexts(WidgetDataLoader.buildState(listOf(lesson), day.atTime(now)) as WidgetState.Ready, now)
        return title to sub.replace(Regex("[\u2060\u00A0]+"), " ").replace("  ", " ")
    }

    private val whole = listOf(group("fizyka", "J. Kowalski", "105"))
    private val divided = listOf(group("j.angielski-1/2", "J. Kowalski", "105"), group("j.niemiecki-2/2", "A. Lis", "211"))

    @Test fun ordinaryLesson() {
        assertEquals("3. fizyka" to "Dziś 09:50 · s. 105", texts(lesson(whole), "08:00"))
        assertEquals("3. fizyka" to "Za 12 min · s. 105", texts(lesson(whole), "09:38"))
        assertEquals("3. fizyka" to "Teraz · zostało 5 min", texts(lesson(whole), "10:30"))
    }

    /** Dawniej kafelek pokazywał przy takiej lekcji tylko salę drugiej grupy, jakby nic się nie zmieniło. */
    @Test fun releasedGroupIsMentioned() =
        assertEquals("3. j.niemiecki" to "Za 12 min · s. 211 · Grupa 1 nie ma zajęć",
            texts(lesson(divided, sub(1, "Uczniowie zwolnieni do domu")), "09:38"))

    @Test fun substitutionOfOneGroupIsMentioned() =
        assertEquals("3. j.angielski / j.niemiecki" to "Teraz · zostało 5 min · Grupa 2: J. Nowak · s. 302",
            texts(lesson(divided, sub(2, "302", "J. Nowak")), "10:30"))

    @Test fun substitutionOfTheWholeClassKeepsTeacherAndAddsNotes() {
        assertEquals("3. fizyka" to "Za 12 min · s. 302 · J. Nowak", texts(lesson(whole, sub(null, "302", "J. Nowak")), "09:38"))
        assertEquals("3. fizyka" to "Za 12 min · s. 302 · J. Nowak · za ostatnią lekcję",
            texts(lesson(whole, sub(null, "302", "J. Nowak", "za ostatnią lekcję")), "09:38"))
    }
}
