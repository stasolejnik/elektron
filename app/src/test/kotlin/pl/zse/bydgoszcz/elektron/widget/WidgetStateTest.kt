package pl.zse.bydgoszcz.elektron.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook

/** Stan widżetów (i kafelka) w konkretnych chwilach tygodnia — bez zależności od zegara. */
class WidgetStateTest {

    private val friday = LocalDate.of(2026, 10, 2)          // piątek
    private val monday = LocalDate.of(2026, 10, 5)

    private fun lesson(date: LocalDate, n: Int, from: String, to: String, subject: String = "mat") =
        Lesson("$date-$n", "o3", "1D", date, DayOfWeek.PIATEK, n, LocalTime.parse(from), LocalTime.parse(to),
            listOf(LessonGroup(subject, "Ch", null, null, "105", null, null, null)), null, null)

    private val week = listOf(
        lesson(friday, 3, "09:50", "10:35"),
        lesson(friday, 4, "10:45", "11:30"),
        lesson(friday, 5, "11:40", "12:25"),
        lesson(monday, 1, "08:00", "08:45")
    )

    private fun at(date: LocalDate, time: String) = WidgetDataLoader.buildState(week, LocalDateTime.of(date, LocalTime.parse(time)))

    @Test fun hiddenSlotDisappearsFromDayAndFocusMovesToNextLesson() {
        val adjusted = week.map { it.copy(hidden = it.number == 4) }
        val state = WidgetDataLoader.buildState(adjusted, friday.atTime(11, 0)) as WidgetState.Ready
        assertEquals(listOf(3, 5), state.lessons.map { it.number })
        assertEquals(5, state.focus.number)
        assertFalse(state.focusIsNow)
    }

    @Test
    fun duringLesson() {
        val st = at(friday, "11:00") as WidgetState.Ready
        assertEquals(4, st.focus.number)
        assertTrue(st.focusIsNow)
        assertNull(st.breakFrom)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 30)), st.nextChangeAt)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 1)), st.refreshAt)   // co minutę w trakcie lekcji
    }

    @Test
    fun duringBreak() {
        val st = at(friday, "11:35") as WidgetState.Ready
        assertEquals(5, st.focus.number)
        assertFalse(st.focusIsNow)
        assertEquals(LocalTime.of(11, 30), st.breakFrom)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 36)), st.refreshAt)  // co minutę w przerwie
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 40)), (at(friday, "11:39:30") as WidgetState.Ready).refreshAt)  // dzwonek wcześniej niż +1 min
    }

    @Test
    fun widgetWakesOnlyWhenTheDisplayChanges() {
        // Przed pierwszą lekcją: następne odświeżenie dopiero na początku odliczania (30 min przed),
        // potem co minutę.
        assertEquals(LocalDateTime.of(friday, LocalTime.of(9, 20)), (at(friday, "09:00") as WidgetState.Ready).refreshAt)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(9, 26)), (at(friday, "09:25") as WidgetState.Ready).refreshAt)
        // Wieczorem (widżet pokazuje następny dzień) - jedno odświeżenie o północy, nie co 5 min.
        assertEquals(LocalDateTime.of(friday.plusDays(1), LocalTime.of(0, 1)), (at(friday, "23:30") as WidgetState.Ready).refreshAt)
        // Okienko (długa luka) przed lekcją - bez wybudzeń do początku odliczania.
        val gap = WidgetDataLoader.buildState(listOf(lesson(friday, 1, "08:00", "08:45"), lesson(friday, 4, "10:45", "11:30")),
            LocalDateTime.of(friday, LocalTime.of(9, 0))) as WidgetState.Ready
        assertNull(gap.breakFrom)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(10, 15)), gap.refreshAt)
    }

    @Test
    fun beforeFirstLessonIsNotBreak() {
        val st = at(friday, "09:00") as WidgetState.Ready
        assertEquals(3, st.focus.number)
        assertNull("przed pierwszą lekcją to nie przerwa", st.breakFrom)
    }

    @Test
    fun afterSchoolShowsNextSchoolDay() {
        val st = at(friday, "15:00") as WidgetState.Ready
        assertFalse(st.isToday)
        assertEquals(1, st.focus.number)
        assertEquals("Poniedziałek", st.dayLabel)
        assertEquals(LocalDateTime.of(friday.plusDays(1), LocalTime.of(0, 1)), st.nextChangeAt)
    }

    @Test
    fun sundayEveningShowsTomorrow() {
        val st = at(monday.minusDays(1), "20:00") as WidgetState.Ready
        assertEquals("Jutro", st.dayLabel)
    }

    @Test
    fun noLessonsInRange() {
        val empty = WidgetDataLoader.buildState(emptyList(), LocalDateTime.of(friday, LocalTime.NOON)) as WidgetState.NoLessons
        // Pusta baza (nowy telefon bez sieci) to nie dzień bez lekcji.
        assertEquals("Brak zapisanego planu. Otwórz aplikację, żeby go pobrać.", empty.message)
        assertEquals("Brak lekcji w najbliższych dniach.", WidgetState.NoLessons("1A").message)
        // Wakacje: planu też nie ma w bazie, ale pobranie go nic nie zmieni.
        val calendar = SchoolCalendar.enabled
        SchoolCalendar.enabled = true
        try {
            val summer = WidgetDataLoader.buildState(emptyList(), LocalDateTime.of(2027, 7, 14, 12, 0)) as WidgetState.NoLessons
            assertEquals("Brak lekcji w najbliższych dniach.", summer.message)
        } finally { SchoolCalendar.enabled = calendar }
    }

    @Test
    fun substitutionShowsTeacherRoomAndNotes() {
        // Zgłoszenie beta testera: przy zastępstwie na pierwszym planie nauczyciel, nie sala,
        // a uwagi ze strony ("za ostatnią lekcję") mają być widoczne.
        val sub = Substitution(
            "s", friday, 3, "1D", null, "211", "M. Zelek", "za ostatnią lekcję", "J.Siepniewska-Stańczyk")
        val lessons = listOf(lesson(friday, 3, "09:50", "10:35").copy(substitution = sub))
        val st = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(9, 0))) as WidgetState.Ready
        assertEquals("M. Zelek", st.focus.title)
        assertEquals("mat", st.focus.originalSubject)
        assertTrue(st.focus.detail.orEmpty().startsWith("Za: mat"))
        val hidden = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(9, 0)),
            emptyMap(), WidgetLook(showTeacher = false, showRoom = false)) as WidgetState.Ready
        assertEquals("mat", hidden.focus.title)
        assertNull(hidden.focus.room)
        assertNull(hidden.focus.detail)
        assertEquals(hidden.focus.timeRange, hidden.focus.dayPlanMeta(null))
        assertTrue(st.focus.dayPlanMeta(null).contains("Za: mat"))
        assertEquals("211", st.focus.room)
        assertEquals("za ostatnią lekcję", st.focus.note)
    }

    @Test
    fun customSubjectNameIsUsed() {
        // Własna nazwa z Ustawień -> Przedmioty trafia też do widżetów (dla każdej grupy przedmiotu).
        val lessons = listOf(lesson(friday, 3, "09:50", "10:35", subject = "wf-j1"))
        val styles = mapOf("wf" to SubjectStyle(name = "WF"))
        val st = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(9, 0)), styles) as WidgetState.Ready
        assertEquals("WF", st.focus.title)
    }

    @Test
    fun widgetLookHidesTeacherAndRoom() {
        val lessons = listOf(lesson(friday, 3, "09:50", "10:35"))
        val look = WidgetLook(showTeacher = false, showRoom = false)
        val st = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(9, 0)), emptyMap(), look) as WidgetState.Ready
        assertEquals(null, st.focus.detail)
        assertEquals(null, st.focus.room)
    }

    @Test
    fun customSubjectColorReachesWidget() {
        // Kolor z Ustawień -> Przedmioty trafia do widżetów; zastępstwo zostaje w kolorze zastępstw.
        val lessons = listOf(lesson(friday, 3, "09:50", "10:35", subject = "wf-j1"))
        val styles = mapOf("wf" to SubjectStyle(color = 0xFF7CB342))
        val st = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(9, 0)), styles) as WidgetState.Ready
        assertEquals(0xFF7CB342, st.focus.color)
        assertEquals(null, (WidgetDataLoader.buildState(listOf(lesson(friday, 3, "09:50", "10:35")),
            LocalDateTime.of(friday, LocalTime.of(9, 0)), styles) as WidgetState.Ready).focus.color)
    }

    @Test
    fun freePeriodIsNotBreak() {
        // Lekcja 4. innej grupy (po filtrze brak): okienko 10:35-11:40 to nie przerwa -
        // bez paska przerwy i bez "Lekcja za 52 min".
        val lessons = week.filter { it.number != 4 }
        val st = WidgetDataLoader.buildState(lessons, LocalDateTime.of(friday, LocalTime.of(10, 48))) as WidgetState.Ready
        assertEquals(5, st.focus.number)
        assertNull(st.breakFrom)
    }

    @Test
    fun lessonWithoutGroupsTeacherOrRoomDoesNotBreakWidget() {
        val bare = listOf(
            Lesson("a", "o3", "", friday, DayOfWeek.PIATEK, 1, LocalTime.of(8, 0), LocalTime.of(8, 45),
                emptyList(), null, null),
            Lesson("b", "o3", "", friday, DayOfWeek.PIATEK, 2, LocalTime.of(8, 55), LocalTime.of(9, 40),
                emptyList(), "Wycieczka", null),
            Lesson("c", "o3", "", friday, DayOfWeek.PIATEK, 3, LocalTime.of(9, 50), LocalTime.of(10, 35),
                listOf(LessonGroup(null, null, null, null, null, null, null, null)), null, null)
        )
        val st = WidgetDataLoader.buildState(bare, LocalDateTime.of(friday, LocalTime.of(7, 0))) as WidgetState.Ready
        assertEquals(listOf("Lekcja", "Wycieczka", "Lekcja"), st.lessons.map { it.title })
        assertEquals(listOf<String?>(null, null, null), st.lessons.map { it.room })
        // Pusta baza / brak planu - komunikat zamiast awarii.
        assertTrue(WidgetDataLoader.buildState(emptyList(), LocalDateTime.of(friday, LocalTime.of(7, 0))) is WidgetState.NoLessons)
    }

    // Cel dotknięcia: data POKAZYWANEGO dnia i numer lekcji.

    @Test
    fun targetDuringLessonIsCurrentLesson() {
        val st = at(friday, "11:00")
        assertEquals(LessonTarget(friday, 4), WidgetTargets.focus(st))
    }

    @Test
    fun targetDuringBreakIsNextLesson() {
        val st = at(friday, "11:35")
        assertEquals(LessonTarget(friday, 5), WidgetTargets.focus(st))
    }

    @Test
    fun targetBeforeLessonsToday() {
        assertEquals(LessonTarget(friday, 3), WidgetTargets.focus(at(friday, "07:00")))
    }

    @Test
    fun targetOfNextDayLessonHasThatDaysDate() {
        // Piątek po lekcjach: widżet pokazuje poniedziałek - cel to poniedziałek, nie dziś.
        val st = at(friday, "15:00")
        assertEquals(LessonTarget(monday, 1), WidgetTargets.focus(st))
        assertEquals(LessonTarget(monday, 1), WidgetTargets.lesson(st, 0))
    }

    @Test
    fun rowTargetsForDayPlan() {
        val st = at(friday, "07:00")
        assertEquals(listOf(3, 4, 5), (0..2).map { WidgetTargets.lesson(st, it)?.lessonNumber })
        assertTrue((0..2).all { WidgetTargets.lesson(st, it)?.date == friday })
        assertNull(WidgetTargets.lesson(st, 3))
        assertNull(WidgetTargets.lesson(st, -1))
    }

    @Test
    fun noTargetWithoutLessons() {
        val empty = WidgetDataLoader.buildState(emptyList(), LocalDateTime.of(friday, LocalTime.of(7, 0)))
        assertNull(WidgetTargets.focus(empty))
        assertNull(WidgetTargets.lesson(empty, 0))
        assertNull(WidgetTargets.focus(WidgetState.NoClass))
    }
    @Test fun failedLiveReadKeepsLastPlanAndMarksItAsSaved() {
        val old = at(friday, "11:00") as WidgetState.Ready
        val failed = retainWidgetData(old, WidgetState.Failed) as WidgetState.Ready
        assertEquals(old.lessons, failed.lessons)
        assertTrue(failed.readError)
        assertEquals(old, retainWidgetData(failed, old))
        assertEquals(WidgetState.Failed, retainWidgetData(WidgetState.NoClass, WidgetState.Failed))
        val subs = SubsWidgetState.Ready("1D", emptyList())
        assertTrue((retainSubsWidgetData(subs, SubsWidgetState.Failed) as SubsWidgetState.Ready).readError)
    }


    @Test
    fun freedLessonsAreNotCurrentOrNext() {
        fun freed(date: LocalDate, n: Int, info: String) = Substitution(
            "f$n", date, n, "1D", null, info, null, null, "J.Nauczyciel")
        // Rano: klasa przychodzi później - odliczanie do 2. lekcji, a nie do zwolnionej 1.
        val morning = listOf(
            lesson(friday, 1, "08:00", "08:45").copy(substitution = freed(friday, 1, "Uczniowie przychodzą później")),
            lesson(friday, 2, "08:55", "09:40"))
        val st = WidgetDataLoader.buildState(morning, LocalDateTime.of(friday, LocalTime.of(7, 30))) as WidgetState.Ready
        assertEquals(2, st.focus.number)
        assertEquals(2, st.lessons.size)                          // zwolniona lekcja dalej na liście
        assertEquals("zwolniona lekcja jeszcze przed nami - nie \"za Tobą\"", 0, st.firstNotPastIndex)
        // Po południu: reszta lekcji zwolniona - widżet pokazuje następny dzień zamiast "Teraz".
        val afternoon = listOf(
            lesson(friday, 1, "08:00", "08:45"),
            lesson(friday, 2, "08:55", "09:40").copy(substitution = freed(friday, 2, "Uczniowie zwolnieni do domu")),
            lesson(monday, 1, "08:00", "08:45"))
        val later = WidgetDataLoader.buildState(afternoon, LocalDateTime.of(friday, LocalTime.of(9, 0))) as WidgetState.Ready
        assertEquals(monday, later.date)
        assertFalse(later.isToday)
    }

    @Test
    fun widgetFollowsLessonClockEveryMinute() {
        // Ta sama reguła co strona główna: trwająca / przerwa / odliczanie liczone identycznie.
        val freedSub = Substitution("f", friday, 4, "1D", null, "Uczniowie zwolnieni do domu", null, null, "X")
        val day = listOf(lesson(friday, 1, "08:00", "08:45"), lesson(friday, 3, "09:50", "10:35"),
            lesson(friday, 4, "10:45", "11:30").copy(substitution = freedSub), lesson(friday, 5, "11:40", "12:25"))
        var t = LocalDateTime.of(friday, LocalTime.of(7, 0))
        while (t.toLocalTime() < LocalTime.of(12, 25)) {
            val st = WidgetDataLoader.buildState(day, t) as WidgetState.Ready
            val text = widgetTimeStatus(st, t.toLocalTime())
            val expected = when (val c = LessonClock.status(day, t)) {
                is LessonClock.During -> "Zostało ${c.minutesLeft} min"
                is LessonClock.Break -> "Lekcja za ${c.minutesUntil} min"
                is LessonClock.Before -> c.minutesUntil?.let { "Za $it min" }
                else -> null
            }
            assertEquals("o $t", expected, text)
            t = t.plusMinutes(1)
        }
    }

    @Test
    fun countdownOnlyInLast30MinutesAndNotForAnotherDay() {
        assertNull(widgetTimeStatus(at(friday, "09:00") as WidgetState.Ready, LocalTime.of(9, 0)))
        assertEquals("Za 15 min", widgetTimeStatus(at(friday, "09:35") as WidgetState.Ready, LocalTime.of(9, 35)))
        assertEquals("ZA 15 MIN", widgetCompactLabel(at(friday, "09:35") as WidgetState.Ready, LocalTime.of(9, 35), "NASTĘPNA"))
        assertEquals("TERAZ · 30 MIN", widgetCompactLabel(at(friday, "11:00") as WidgetState.Ready, LocalTime.of(11, 0), "TERAZ"))
        assertEquals("PRZERWA · 5 MIN", widgetCompactLabel(at(friday, "11:35") as WidgetState.Ready, LocalTime.of(11, 35), "PRZERWA"))
        // Wieczorem widżet pokazuje poniedziałek - bez "Za X min".
        val evening = at(friday, "23:30") as WidgetState.Ready
        assertNull(widgetTimeStatus(evening, LocalTime.of(23, 30)))
        assertEquals("PONIEDZIAŁEK", widgetCompactLabel(evening, LocalTime.of(23, 30), "PONIEDZIAŁEK"))
    }

    @Test
    fun followingLessonSkipsFreedLessons() {
        val freedSub = Substitution("f", friday, 4, "1D", null, "Uczniowie zwolnieni do domu", null, null, "X")
        val day = listOf(lesson(friday, 3, "09:50", "10:35"),
            lesson(friday, 4, "10:45", "11:30").copy(substitution = freedSub), lesson(friday, 5, "11:40", "12:25", "fiz"))
        val st = WidgetDataLoader.buildState(day, LocalDateTime.of(friday, LocalTime.of(10, 0))) as WidgetState.Ready
        assertEquals(3, st.focus.number)
        assertEquals(5, st.following?.number)
        assertEquals("Potem: 5. fiz · 11:40 · s.\u2060\u00A0\u2060105", followingShort(st.following!!))
        // Ostatnia lekcja - nie ma kolejnej.
        assertNull((WidgetDataLoader.buildState(day, LocalDateTime.of(friday, LocalTime.of(12, 0))) as WidgetState.Ready).following)
    }

    private fun plan(height: Float, scale: Float = 1f, status: Boolean = true, following: Boolean = true, detail: Boolean = true, note: Boolean = false) =
        WidgetNoteLayout.nextLesson(height, scale, hasStatus = status, hasProgress = status, hasDetail = detail,
            hasSchoolNote = false, hasFollowing = following, hasUserNote = note)

    @Test
    fun smallestWidgetKeepsEssentialsAndShowsNextLessonIfItFits() {
        val p = plan(110f)
        assertEquals(1, p.titleLines)
        assertFalse(p.bigNumber)
        // 110 dp: kolejna lekcja w jednej linii; czas zostaje w nagłówku (bez wiersza z paskiem).
        assertEquals(1, p.followingLines)
        assertFalse(p.timeRow)
        // Bez kolejnej lekcji to miejsce dostaje czas z paskiem.
        assertTrue(plan(110f, following = false).timeRow)
    }

    @Test
    fun mediumWidgetUsesSpaceInsteadOfLeavingAGap() {
        // Przypadek ze zrzutu: ok. 150 dp i powiększona czcionka - czas z paskiem i kolejna lekcja.
        val p = plan(150f, scale = 1.3f, detail = false)
        assertTrue(p.timeRow)
        assertEquals(1, p.followingLines)
        val roomy = plan(220f)
        assertTrue(roomy.timeRow)
        assertEquals(2, roomy.followingLines)
        assertTrue(roomy.detail)
        assertEquals(2, roomy.titleLines)
    }

    @Test
    fun leftoverSpaceGoesToNoteThenBigNumber() {
        assertTrue(plan(320f, note = true).noteLines > 0)
        assertTrue(plan(320f).bigNumber)
        assertFalse(plan(160f).bigNumber)
        // Większa czcionka - mniej mieści się w tej samej wysokości.
        assertTrue(plan(160f, scale = 2f).followingLines <= plan(160f).followingLines)
    }

    @Test
    fun dayEndLineWhenEnabled() {
        // Piątek: lekcje 3-5 do 12:25.
        val off = WidgetDataLoader.buildState(week, LocalDateTime.of(friday, LocalTime.of(10, 15))) as WidgetState.Ready
        assertNull(widgetDayEnd(off, LocalTime.of(10, 15)))
        val on = WidgetDataLoader.buildState(week, LocalDateTime.of(friday, LocalTime.of(10, 15)), showDayEnd = true) as WidgetState.Ready
        assertEquals("Do końca lekcji: 2 h 10 min · do 12:25", widgetDayEnd(on, LocalTime.of(10, 15)))
        assertEquals("Do końca lekcji: 45 min · do 12:25", widgetDayEnd(on, LocalTime.of(11, 40)))
        assertNull(widgetDayEnd(on, LocalTime.of(12, 25)))
        // Po lekcjach widżet pokazuje poniedziałek - bez linii.
        val evening = WidgetDataLoader.buildState(week, LocalDateTime.of(friday, LocalTime.of(15, 0)), showDayEnd = true) as WidgetState.Ready
        assertNull(widgetDayEnd(evening, LocalTime.of(15, 0)))
    }

    @Test
    fun dayEndRefreshesEveryMinuteEvenInAWindow() {
        val gapDay = listOf(lesson(friday, 1, "08:00", "08:45"), lesson(friday, 4, "10:45", "11:30"))
        val at = LocalDateTime.of(friday, LocalTime.of(9, 0))
        assertEquals(LocalDateTime.of(friday, LocalTime.of(10, 15)), (WidgetDataLoader.buildState(gapDay, at) as WidgetState.Ready).refreshAt)
        assertEquals(at.plusMinutes(1), (WidgetDataLoader.buildState(gapDay, at, showDayEnd = true) as WidgetState.Ready).refreshAt)
    }

    @Test
    fun liveCountdownRefreshesOnTheFullMinute() {
        // Narysowany o 11:00:40 w trakcie lekcji - następne odświeżenie o 11:01:00, a nie 11:01:40
        // ("zostało X min" zmienia się z pełną minutą, jak w powiadomieniu na żywo).
        val st = at(friday, "11:00:40") as WidgetState.Ready
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 1)), st.refreshAt)
        assertEquals(LocalDateTime.of(friday, LocalTime.of(11, 2)), nextFullMinute(LocalDateTime.of(friday, LocalTime.of(11, 1))))
    }
}
