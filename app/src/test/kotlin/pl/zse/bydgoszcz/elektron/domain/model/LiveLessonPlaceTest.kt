package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.widget.WidgetDataLoader
import pl.zse.bydgoszcz.elektron.widget.WidgetState
import java.time.LocalDate
import java.time.LocalTime

/** Powiadomienie na żywo a zmiana miejsca bez wpisanego zastępcy ("Zajęcia Świetlicowe", sama sala). */
class LiveLessonPlaceTest {

    private val day = LocalDate.of(2026, 10, 5)

    private fun lesson(n: Int, from: String, to: String, sub: Substitution? = null) =
        Lesson("l$n", "o1", "1A", day, DayOfWeek.PONIEDZIALEK, n, LocalTime.parse(from), LocalTime.parse(to),
            listOf(LessonGroup("fizyka", "Ko", null, "J. Kowalski", "20", null, null, null)), null, sub)

    private fun sub(info: String, substitute: String? = null) =
        Substitution("s", day, 2, "1A", null, info, substitute, null, "J. Kowalski")

    private fun plan(sub: Substitution?) = listOf(lesson(1, "08:00", "08:45"), lesson(2, "08:50", "09:35", sub), lesson(3, "09:45", "10:30"))

    private fun plain(text: String) = text.replace("\u2060", "").replace('\u00A0', ' ')

    /**
     * Szkoła wpisała klasie "Zajęcia Świetlicowe" (bez zastępcy): powiadomienie na żywo mówi o świetlicy jak Start, widżet
     * i przypomnienie. Dawniej zwinięte wysyłało ucznia na fizykę do s. 20.
     */
    @Test fun schoolInfoReplacesThePlannedRoom() {
        val changed = plan(sub("Zajęcia Świetlicowe"))
        // Punkt odniesienia: widżet i przypomnienie.
        val widget = WidgetDataLoader.buildState(changed, day.atTime(9, 0)) as WidgetState.Ready
        assertEquals("Zajęcia Świetlicowe", widget.focus.title)
        assertEquals(null, widget.focus.room)
        assertEquals("Zajęcia Świetlicowe", LessonReminders.describe(changed[1], emptyMap()).first)

        val before = plain(LiveLesson.content(changed, day.atTime(8, 47))!!.text)
        val during = plain(LiveLesson.content(changed, day.atTime(9, 0))!!.text)
        val texts = "$before | $during"
        assertFalse(texts, "s. 20" in before || "s. 20" in during)
        assertTrue(texts, "Zajęcia Świetlicowe" in before && "Zajęcia Świetlicowe" in during)
    }

    /** Rozwinięta treść nie łączy informacji szkoły z salą z planu ("Zajęcia Świetlicowe · s. 20"). */
    @Test fun expandedTextDoesNotPutTheInfoInThePlannedRoom() {
        val lines = LiveLesson.content(plan(sub("Zajęcia Świetlicowe")), day.atTime(9, 0))!!.lines.map(::plain)
        assertFalse(lines.toString(), lines.any { "Zajęcia Świetlicowe" in it && "s. 20" in it })
    }

    /** Sama nowa sala, bez zastępcy: nowa sala, a nie sala z planu. */
    @Test fun newRoomWithoutASubstituteIsShown() {
        val changed = plan(sub("216"))
        assertTrue(plain(LessonReminders.describe(changed[1], emptyMap()).second).contains("s. 216"))
        assertEquals("Teraz: 2. fizyka · s. 216", plain(LiveLesson.content(changed, day.atTime(9, 0))!!.text))
    }

    /** Zastępca i informacja zamiast numeru sali - bez sali z planu. */
    @Test fun infoNextToTheSubstituteReplacesThePlannedRoom() {
        val content = LiveLesson.content(plan(sub("Zajęcia w auli", "C. Wzorowa")), day.atTime(9, 0))!!
        assertEquals("Teraz: 2. fizyka · Zajęcia w auli", plain(content.text))
        assertEquals("Teraz: 2. fizyka · C. Wzorowa · Zajęcia w auli, do 09:35", plain(content.lines.first()))
    }

    /** Kontrola: zastępca z salą i zwykła lekcja - bez zmian. */
    @Test fun ordinaryLessonAndSubstituteStayAsTheyAre() {
        assertEquals("Teraz: 2. fizyka · s. 20", plain(LiveLesson.content(plan(null), day.atTime(9, 0))!!.text))
        assertEquals("Teraz: 2. fizyka · s. 216", plain(LiveLesson.content(plan(sub("216", "C. Wzorowa")), day.atTime(9, 0))!!.text))
    }
}
