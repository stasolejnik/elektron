package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LessonRemindersTest {

    private val mon = LocalDate.of(2026, 10, 5)
    private val tue = mon.plusDays(1)
    private fun lesson(date: LocalDate, n: Int, from: String, to: String) =
        Lesson("$date-$n", "o3", "1D", date, DayOfWeek.PONIEDZIALEK, n, LocalTime.parse(from), LocalTime.parse(to), emptyList(), null, null)

    private val lessons = listOf(
        lesson(mon, 1, "08:00", "08:45"),
        lesson(mon, 2, "08:50", "09:35"),     // przerwa 5 min
        lesson(mon, 3, "09:50", "10:35"),     // przerwa 15 min
        lesson(tue, 2, "08:50", "09:35")
    )
    private fun at(date: LocalDate, t: String) = LocalDateTime.of(date, LocalTime.parse(t))

    @Test fun hiddenFirstLessonDoesNotTriggerAnAlarmOrStartTheDay() {
        val remaining = lessons.drop(1)
        val hidden = listOf(lessons.first().copy(hidden = true)) + remaining
        val settings = ReminderSettings(ReminderMode.FIRST, 10)
        assertNull(LessonReminders.due(hidden, 1, at(mon, "08:00"), at(mon, "07:50"), settings))
        assertEquals(2, LessonReminders.next(hidden, at(mon, "06:00"), settings)!!.lesson.number)
        assertEquals(LiveLesson.window(remaining, mon), LiveLesson.window(hidden, mon))
        assertEquals(LessonClock.status(remaining, at(mon, "08:25")), LessonClock.status(hidden, at(mon, "08:25")))
    }

    @Test fun offGivesNothing() {
        assertNull(LessonReminders.next(lessons, at(mon, "06:00"), ReminderSettings(ReminderMode.OFF)))
    }

    @Test fun firstLessonOnly() {
        val s = ReminderSettings(ReminderMode.FIRST, 10)
        assertEquals(at(mon, "07:50"), LessonReminders.next(lessons, at(mon, "06:00"), s)!!.at)
        // Po przypomnieniu o pierwszej lekcji poniedziałku - następne jest przed pierwszą lekcją wtorku.
        val r = LessonReminders.next(lessons, at(mon, "07:55"), s, handled = LessonReminders.key(1, at(mon, "08:00")))!!
        assertEquals(at(tue, "08:40"), r.at)
        assertEquals("$tue-2", r.lesson.id)
    }

    @Test fun everyLessonMovesToBreakStart() {
        val s = ReminderSettings(ReminderMode.EVERY, 10)
        // Przerwa 5 min: przypomnienie o 2. lekcji na początku przerwy, nie w trakcie 1. lekcji.
        val r2 = LessonReminders.next(lessons, at(mon, "08:00"), s, handled = LessonReminders.key(1, at(mon, "08:00")))!!
        assertEquals("$mon-2", r2.lesson.id)
        assertEquals(at(mon, "08:45"), r2.at)
        // Przerwa 15 min: normalnie 10 min przed.
        val r3 = LessonReminders.next(lessons, at(mon, "08:46"), s, handled = LessonReminders.key(2, at(mon, "08:50")))!!
        assertEquals(at(mon, "09:40"), r3.at)
    }

    @Test fun overdueReminderStaysQueuedUntilHandled() {
        // Niedokładny alarm na 07:50 jeszcze nie przyszedł, a o 07:51 kończy się synchronizacja:
        // przeliczenie nie może go zastąpić przypomnieniem na wtorek.
        val s = ReminderSettings(ReminderMode.FIRST, 10)
        val pending = LessonReminders.next(lessons, at(mon, "07:51"), s)!!
        assertEquals("$mon-1", pending.lesson.id)
        assertEquals(at(mon, "07:50"), pending.at)
        // Po obsłużeniu alarmu - następne przypomnienie.
        val after = LessonReminders.next(lessons, at(mon, "07:51"), s, handled = LessonReminders.key(pending))!!
        assertEquals("$tue-2", after.lesson.id)
        // Po oknie dostarczenia (5 min po początku lekcji) spóźnione przypomnienie przepada.
        assertEquals("$tue-2", LessonReminders.next(lessons, at(mon, "08:06"), s)!!.lesson.id)
    }

    @Test fun nothingAfterLastLesson() {
        assertNull(LessonReminders.next(lessons, at(tue, "09:00"), ReminderSettings(ReminderMode.EVERY, 10)))
    }

    @Test fun titleCountsRealMinutes() {
        val start = at(mon, "08:00")
        assertEquals("Za 10 min: mat", LessonReminders.title("mat", start, at(mon, "07:50")))
        assertEquals("Za 3 min: mat", LessonReminders.title("mat", start, at(mon, "07:57:30")))
        assertEquals("Teraz: mat", LessonReminders.title("mat", start, at(mon, "08:00")))
    }

    @Test fun describeUsesCustomNameRoomAndTeacher() {
        val l = lesson(mon, 1, "08:00", "08:45").copy(
            groups = listOf(LessonGroup("wf-j1", "Ko", null, "J. Kowalski", "sg", null, null, null)))
        val (what, body) = LessonReminders.describe(l, mapOf("wf" to SubjectStyle(name = "WF")))
        assertEquals("WF", what)
        assertEquals("1. lekcja, 08:00-\u206008:45 · s.\u2060\u00A0\u2060sg · J. Kowalski", body)
    }

    @Test fun substitutionPutsTheLessonInTheTitle() {
        val l = lesson(mon, 6, "12:45", "13:30").copy(
            groups = listOf(LessonGroup("j.polski", "Wr", null, "D. Wróblewska", "111", null, null, null)))
        fun sub(info: String, teacher: String?, notes: String? = null) =
            Substitution("s", mon, 6, "1D", null, info, teacher, notes, "Dagmara Wróblewska")
        // Prawdziwy wpis z 03.11.2026: lekcja z uwag.
        assertEquals("edukacja zdrowotna (zastępstwo)" to "6. lekcja, 12:45-\u206013:30 · D. Musierowicz · s.\u2060\u00A0\u2060111",
            LessonReminders.describe(l.copy(substitution = sub("111", "D. Musierowicz", "edukacja zdrowotna")), emptyMap()))
        // Zwykłe zastępstwo - przedmiot z planu, nie "zastępstwo – M. Zelek".
        assertEquals("j.polski (zastępstwo)" to "6. lekcja, 12:45-\u206013:30 · M. Zelek · s.\u2060\u00A0\u2060211 · za nieobecny oddział",
            LessonReminders.describe(l.copy(substitution = sub("211", "M. Zelek", "za nieobecny oddział")), emptyMap()))
        // Bez zastępcy - informacja szkoły zamiast lekcji, która się nie odbędzie.
        assertEquals("Zajęcia Świetlicowe" to "6. lekcja, 12:45-\u206013:30",
            LessonReminders.describe(l.copy(substitution = sub("Zajęcia Świetlicowe", null)), emptyMap()))
        // Bez zastępcy, ale z salą (lekcja przeniesiona tutaj) - przedmiot z planu i sala z zastępstwa.
        assertEquals("j.polski" to "6. lekcja, 12:45-\u206013:30 · s.\u2060\u00A0\u2060213 · przeniesione z 1h lek.",
            LessonReminders.describe(l.copy(substitution = sub("213", null, "przeniesione z 1h lek.")), emptyMap()))
    }

    @Test fun exemptLessonsAreSkipped() {
        // Klasa przychodzi później: pierwsza lekcja zwolniona - przypomnienie przed drugą.
        val late = Substitution("s", mon, 1, "1D", null, "Uczniowie przychodzą później", null, null, "X")
        val list = listOf(lesson(mon, 1, "08:00", "08:45").copy(substitution = late), lesson(mon, 2, "08:50", "09:35"))
        val r = LessonReminders.next(list, at(mon, "06:00"), ReminderSettings(ReminderMode.FIRST, 10))!!
        assertEquals("$mon-2", r.lesson.id)
        assertEquals(at(mon, "08:40"), r.at)
    }
    @Test fun deliveryRejectsDisabledMovedOrNoLongerFirstLesson() {
        val start = at(mon, "08:50")
        val now = at(mon, "08:45")
        assertEquals(lessons[1], LessonReminders.due(lessons, 2, start, now, ReminderSettings(ReminderMode.EVERY)))
        assertNull(LessonReminders.due(lessons, 2, start, now, ReminderSettings(ReminderMode.OFF)))
        assertNull(LessonReminders.due(lessons, 2, start, now, ReminderSettings(ReminderMode.FIRST)))
        assertNull(LessonReminders.due(lessons.map { if (it.number == 2) it.copy(timeFrom = LocalTime.of(10, 0)) else it },
            2, start, now, ReminderSettings(ReminderMode.EVERY)))
        assertNull(LessonReminders.due(lessons, 2, start, at(mon, "08:55"), ReminderSettings(ReminderMode.EVERY)))
    }

    @Test fun deliveryUsesCurrentSubstitutionAndRejectsExemptLesson() {
        val updated = lessons[0].copy(note = "Zmiana sali")
        assertEquals(updated, LessonReminders.due(listOf(updated), 1, at(mon, "08:00"), at(mon, "07:50"), ReminderSettings(ReminderMode.FIRST)))
        val exempt = updated.copy(substitution = Substitution("s", mon, 1, "1D", null, "Uczniowie przychodzą później", null, null, "X"))
        assertNull(LessonReminders.due(listOf(exempt), 1, at(mon, "08:00"), at(mon, "07:50"), ReminderSettings(ReminderMode.FIRST)))
    }


    @Test fun personalDayOffSkipsAlarmsAndLiveLessonUntilRestored() {
        val hidden = lessons.map { it.copy(personalDayOff = it.date == mon) }
        val s = ReminderSettings(ReminderMode.EVERY, 10)
        assertEquals(tue, LessonReminders.next(hidden, at(mon, "06:00"), s)!!.lesson.date)
        assertNull(LessonReminders.due(hidden, 1, at(mon, "08:00"), at(mon, "07:50"), s))
        assertNull(LiveLesson.window(hidden, mon))
        assertEquals(mon, LessonReminders.next(lessons, at(mon, "06:00"), s)!!.lesson.date)
    }

    /** Lekcja z podziałem bez wybranej grupy: przy dwóch salach dwa nazwiska, nie tylko z pierwszej grupy. */
    @Test fun bothTeachersStandNextToBothRooms() {
        fun group(n: Int, teacher: String?, room: String, ref: String? = null) =
            LessonGroup("j.ang-$n/2", null, null, teacher, room, null, null, ref)
        val l = lesson(mon, 2, "08:55", "09:40").copy(groups = listOf(group(1, "J. Kowalski", "12"), group(2, "A. Nowak", "14")))
        assertEquals("2. lekcja, 08:55-09:40 · s. 12, 14 · J. Kowalski, A. Nowak", Rooms.plain(LessonReminders.describe(l, emptyMap()).second))
        assertEquals("J. Kowalski", JointGroups.teachers(l.copy(groups = listOf(group(1, "J. Kowalski", "12"), group(2, "J. Kowalski", "12")))))
        assertEquals("J. Kowalski", JointGroups.teachers(l.copy(groups = listOf(group(1, null, "12", "#1AF"), group(2, "J. Kowalski", "14")))))
        assertEquals("grupa łączona", JointGroups.teachers(l.copy(groups = listOf(group(1, null, "12", "#RHJ")))))
        assertNull(JointGroups.teachers(l.copy(groups = emptyList())))
    }
}
