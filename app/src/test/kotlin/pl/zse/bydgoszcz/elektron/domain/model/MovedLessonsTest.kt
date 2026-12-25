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
 * Lekcja przeniesiona na inną godzinę albo dzień. Wpisy ze strony szkoły (październik-grudzień 2026), klasa, przedmioty
 * i nauczyciele zmienieni. Dawniej lekcja przeniesiona "na" inny termin znikała ze starego miejsca, a w nowym jej nie było,
 * a lekcja prowadzona "za ostatnią lekcję" zostawała też jako ostatnia.
 */
class MovedLessonsTest {
    private val thursday = LocalDate.of(2026, 10, 22)
    private val friday = thursday.plusDays(1)
    private val times = mapOf(0 to "07:05-07:50", 1 to "08:00-08:45", 2 to "08:55-09:40", 3 to "09:50-10:35", 4 to "10:45-11:30",
        5 to "11:40-12:25", 6 to "12:45-13:30", 7 to "13:40-14:25", 8 to "14:45-15:30", 9 to "15:40-16:25")

    private fun group(subject: String, room: String = "105", teacher: String = "J. Kowalski") = LessonGroup(subject, "Ko", "n1.html", teacher, room, "s1.html", null, null)
    private fun sub(date: LocalDate, n: Int, info: String, notes: String? = null, group: Int? = null, teacher: String? = null) =
        Substitution("$date|$n|$group|$info", date, n, "1A", group, info, teacher, notes, "Jan Kowalski")
    private fun lesson(date: LocalDate, n: Int, subject: String, vararg subs: Substitution, groups: List<LessonGroup> = listOf(group(subject))): Lesson {
        val (from, to) = times.getValue(n).split('-').map(LocalTime::parse)
        return Lesson("o1|${date.toEpochDay()}|$n", "o1", "1A", date, DayOfWeek.fromIso(date.dayOfWeek.value)!!, n, from, to, groups, null,
            LessonGroups.pickSubstitution(subs.toList(), groups), subs.toList())
    }
    private fun apply(lessons: List<Lesson>, outside: List<Lesson> = emptyList(), extra: List<Substitution> = emptyList(), days: ClosedRange<LocalDate> = thursday..thursday) =
        MovedLessons.apply(lessons, outside, (lessons + outside).flatMap { it.substitutions } + extra, days)
    private fun held(lessons: List<Lesson>) = lessons.filter(SubstitutionDisplay::takesPlace).map { it.number to it.groups.first().subject }

    /** "8 | przeniesiona na 22.10.2026 (0)", "9 | przeniesiona na 22.10.2026 (1)": klasa zaczyna o 7:05, a nie o 8:55. */
    @Test fun lastTwoLessonsMovedToTheMorning() {
        val plan = (2..7).map { lesson(thursday, it, "matematyka") } +
            lesson(thursday, 8, "fizyka", sub(thursday, 8, "przeniesiona na 22.10.2026 (0)", "Zajęcia przeniesione na 0 h lek. do sali 215")) +
            lesson(thursday, 9, "chemia", sub(thursday, 9, "przeniesiona na 22.10.2026 (1)", "Zajęcia przeniesione na 1 h lek. do sali 215"))
        assertEquals(2, plan.first(SubstitutionDisplay::takesPlace).number)   // tak widziała to dawna wersja

        val day = apply(plan)
        assertEquals((0..9).toList(), day.map { it.number })
        assertEquals(listOf(0 to "fizyka", 1 to "chemia") + (2..7).map { it to "matematyka" }, held(day))
        val first = day.first()
        assertEquals("07:05-07:50", "${first.timeFrom}-${first.timeTo}")
        assertEquals("215", first.groups.single().room)
        assertNull("odnośnik do planu dawnej sali", first.groups.single().roomUrl)
        assertEquals("Przeniesiona z 8. lekcji", first.note)

        // Przypomnienie, powiadomienie na żywo, widżet, dojazd i koniec lekcji liczą się z tego samego planu.
        val now = thursday.atTime(6, 50)
        val settings = ReminderSettings(ReminderMode.FIRST, 10)
        assertEquals(thursday.atTime(6, 55), LessonReminders.next(day, now, settings)!!.at)
        assertEquals("fizyka" to "0. lekcja, ${DateTexts.hours(first.timeFrom, first.timeTo)} · ${Rooms.label("215")} · J. Kowalski · Przeniesiona z 8. lekcji",
            LessonReminders.describe(first, emptyMap()))
        val live = LiveLesson.content(day, now)!!
        assertEquals(0, live.target.lessonNumber)
        assertTrue(live.lines.toString(), "Przeniesiona z 8. lekcji" in live.lines)
        assertEquals(LocalTime.of(14, 25), live.windowEnd.toLocalTime())
        assertEquals(LocalTime.of(7, 5), TransitCommute.target(day, now)!!.start.toLocalTime())
        val widget = WidgetDataLoader.buildState(day, now) as WidgetState.Ready
        assertEquals(listOf<Any?>(0, "fizyka", "215", "Przeniesiona z 8. lekcji", true), widget.focus.let { listOf(it.number, it.title, it.room, it.note, it.isSubstitution) })
        assertTrue(TimetableShare.text(thursday, day).contains("0. 07:05-07:50\nfizyka · s. 215 · J. Kowalski\nPrzeniesiona z 8. lekcji"))
    }

    /** "8 | przeniesiona na 23.10.2026 (7)" pod czwartkiem: w piątek klasa kończy o 14:25, a nie o 13:30. */
    @Test fun lessonMovedToAnotherDay() {
        val moved = lesson(thursday, 8, "matematyka", sub(thursday, 8, "przeniesiona na 23.10.2026 (7)", "Matematyka przełożona na piątek na 7 h lekcyjną."))
        val fridayPlan = (1..6).map { lesson(friday, it, "fizyka") }
        for ((lessons, outside, days) in listOf(
            Triple(fridayPlan, listOf(moved), friday..friday),                       // widok samego piątku
            Triple(listOf(moved) + fridayPlan, emptyList(), thursday..friday))) {     // widok od czwartku
            val day = apply(lessons, outside, days = days).filter { it.date == friday }
            assertEquals((1..7).toList(), day.map { it.number })
            assertEquals("matematyka", day.last().groups.single().subject)
            assertEquals("sala z planu, gdy szkoła nie podała nowej", "105", day.last().groups.single().room)
            assertEquals("Przeniesiona z 22.10, 8. lekcja", day.last().note)
            assertEquals(LocalTime.of(14, 25), SchoolDayEnd.of(day, friday.atTime(8, 0))!!.end)
            assertEquals(DayOfWeek.PIATEK, day.last().dayOfWeek)
        }
        assertEquals("dzień spoza zakresu", listOf(moved), apply(listOf(moved)))
    }

    /** Zamiana dwóch lekcji: "2 | przeniesiona na … (7)" i "7 | przeniesiona na … (2)". Dawniej nie odbywała się żadna. */
    @Test fun twoLessonsSwapped() {
        val first = sub(thursday, 2, "przeniesiona na 22.10.2026 (7)",
            "edukacja zdrowotna z 2 h lekcji. przeniesione na 7 h lek.(sys. oper. z 8 h lek. zrealizowany w poniedziałek); po 7 h lek. uczniowie zwolnieni do domu")
        val second = sub(thursday, 7, "przeniesiona na 22.10.2026 (2)", "Zajęcia przeniesione na 2 h lekcyjną; zajęcia edukacji z 2 h lek. przeniesione na 7 h lek.")
        val plan = listOf(lesson(thursday, 2, "e_zdrowotna", first), lesson(thursday, 3, "fizyka"), lesson(thursday, 7, "syst.oper.", second))
        val day = apply(plan)
        assertEquals(listOf(2 to "syst.oper.", 3 to "fizyka", 7 to "e_zdrowotna"), held(day))
        assertEquals("Przeniesiona z 7. lekcji", day.first().note)
        assertTrue("wpis dotyczył lekcji, która stąd zniknęła", day.first().substitutions.isEmpty())
        // W zakładce Zastępstwa i powiadomieniu "Za: …" zostaje przedmiot, którego dotyczy wpis.
        assertEquals("e_zdrowotna", LessonGroups.withSubject(first, day, emptyMap()).originalSubject)
        assertEquals("syst.oper.", LessonGroups.withSubject(second, day, emptyMap()).originalSubject)
        // Eksport do kalendarza jest bez zmian z zastępstw.
        assertEquals(plan, MovedLessons.undo(day))
    }

    /** Przeniesienie tylko grupy oraz obie grupy osobnymi wpisami. */
    @Test fun groupsMoveSeparatelyOrTogether() {
        val groups = listOf(group("j.angielski-1/2", "301"), group("j.angielski-2/2", "204", "A. Lis"))
        fun plan(vararg subs: Substitution) = listOf(lesson(thursday, 1, "fizyka"), lesson(thursday, 5, "", *subs, groups = groups))
        val one = apply(plan(sub(thursday, 5, "przeniesiona na 22.10.2026 (6)", "na 6 h lek. do sali 12", group = 2)))
        assertEquals(listOf(1, 5, 6), one.map { it.number })
        assertEquals(listOf("j.angielski-2/2" to "12"), one.last().groups.map { it.subject to it.room })
        assertEquals("uczeń z grupy 1 nie ma tej lekcji", listOf(1, 5), LessonGroups.filter(one, mapOf("j.angielski" to "1/2")).filter(SubstitutionDisplay::takesPlace).map { it.number })
        assertEquals("a z grupy 2 ma ją później", listOf(1, 6), LessonGroups.filter(one, mapOf("j.angielski" to "2/2")).filter(SubstitutionDisplay::takesPlace).map { it.number })

        val both = apply(plan(sub(thursday, 5, "przeniesiona na 22.10.2026 (6)", group = 1), sub(thursday, 5, "przeniesiona na 22.10.2026 (6)", group = 2)))
        assertEquals(groups, both.last().groups)
        assertEquals(listOf(1, 6), held(both).map { it.first })
    }

    /** Wpis przy pustym dotąd miejscu dotyczy przeniesionej lekcji. */
    @Test fun changeInTheNewPlaceBelongsToTheMovedLesson() {
        val plan = listOf(lesson(thursday, 3, "fizyka"), lesson(thursday, 8, "chemia", sub(thursday, 8, "przeniesiona na 22.10.2026 (4)")))
        val released = apply(plan, extra = listOf(sub(thursday, 4, "Uczniowie zwolnieni do domu"), sub(thursday, 4, "302", teacher = "A. Lis").copy(classShortName = "2B")))
        assertEquals(listOf(3), held(released).map { it.first })
        assertEquals("Uczniowie zwolnieni do domu", released.first { it.number == 4 }.substitution!!.roomOrInfo)
    }

    /** Gdy coś się nie zgadza, zostaje sama informacja szkoły przy starym terminie - jak dotąd. */
    @Test fun doubtfulEntriesOnlyInform() {
        fun unchanged(why: String, vararg lessons: Lesson) = assertEquals(why, lessons.toList(), apply(lessons.toList()))
        val target = "przeniesiona na 22.10.2026 (7)"
        unchanged("w uwagach inny numer lekcji", lesson(thursday, 5, "fizyka", sub(thursday, 5, target, "Zajęcia przeniesione na czwartek 22.10.2026 na 6 h lek. do sali 204")))
        unchanged("w nowym terminie jest inna lekcja", lesson(thursday, 5, "fizyka", sub(thursday, 5, target)), lesson(thursday, 7, "chemia"))
        unchanged("wpis ma zastępcę", lesson(thursday, 5, "fizyka", sub(thursday, 5, target, teacher = "A. Lis")))
        unchanged("część klasy zostaje", lesson(thursday, 5, "fizyka", sub(thursday, 5, target, "osoby uczęszczające na religię - świetlica")))
        unchanged("sobota", lesson(thursday, 5, "fizyka", sub(thursday, 5, "przeniesiona na 24.10.2026 (1)")))
        unchanged("nie ma takiego dnia", lesson(thursday, 5, "fizyka", sub(thursday, 5, "przeniesiona na 32.10.2026 (1)")))
        unchanged("zmiana sali", lesson(thursday, 5, "fizyka", sub(thursday, 5, "przeniesiona do sali 215")))
        unchanged("przeniesiona skądś", lesson(thursday, 5, "fizyka", sub(thursday, 5, "przeniesiona z 21.10.2026 (7)")))
    }

    /** Godzina nieznanej lekcji z dzwonków szkoły, ale tylko gdy zgadzają się z planem klasy. */
    @Test fun unknownBellIsTakenFromTheSchoolTimetableOnlyWhenItMatches() {
        val moved = lesson(thursday, 8, "fizyka", sub(thursday, 8, "przeniesiona na 22.10.2026 (0)"))
        assertEquals(LocalTime.of(7, 5), apply(listOf(moved, lesson(thursday, 1, "chemia"))).first { it.number == 0 }.timeFrom)
        val otherBells = lesson(thursday, 1, "chemia").copy(timeFrom = LocalTime.of(8, 5), timeTo = LocalTime.of(8, 50))
        assertFalse(apply(listOf(moved, otherBells)).any { it.number == 0 })
        val known = lesson(friday, 0, "chemia").copy(timeFrom = LocalTime.of(7, 10), timeTo = LocalTime.of(7, 55))
        assertEquals("inny dzień tej klasy", LocalTime.of(7, 10), apply(listOf(moved, otherBells, known), days = thursday..friday).first { it.date == thursday && it.number == 0 }.timeFrom)
    }

    /** Dzień skrócony, dzień wolny i ukrycie działają na przeniesionej lekcji jak na każdej innej. */
    @Test fun shortenedDayChangesTheTimeOfAMovedLesson() {
        val day = apply(listOf(lesson(thursday, 1, "chemia"), lesson(thursday, 8, "fizyka", sub(thursday, 8, "przeniesiona na 22.10.2026 (0)"))))
        val shortened = ShortenedLessons.apply(day, mapOf(thursday to "Lekcje skrócone do 30 minut."))
        assertEquals(LocalTime.of(7, 5) to LocalTime.of(7, 35), shortened.first().let { it.timeFrom to it.timeTo })
    }

    // --- Zastępca prowadzi swoją lekcję z innej godziny ("za ostatnią lekcję", "przeniesione z 1h lek.") ---

    private val weekTeachers = listOf("J. Kowalski", "A. Lis", "B. Nowak", "C. Wilk", "D. Kos", "J. Kowalski", "A. Lis", "B. Nowak")
    /** Lekcje 0-7 po jednym nauczycielu (Kowalski ma 0. i 5., Lis 1. i 6., Nowak 2. i 7.) i wpisy szkoły przy podanych lekcjach. */
    private fun fullDay(vararg subs: Substitution) = weekTeachers.mapIndexed { n, teacher ->
        lesson(thursday, n, "przedmiot $n", *subs.filter { it.lessonNumber == n }.toTypedArray(), groups = listOf(group("przedmiot $n", teacher = teacher)))
    }
    private fun notHeld(lessons: List<Lesson>) = lessons.filterNot(SubstitutionDisplay::takesPlace).map { it.number }
    private fun notHeld(notes: String, teacher: String?, at: Int = 4) = notHeld(apply(fullDay(sub(thursday, at, "106", notes, teacher = teacher))))

    /** "4 | s. 106 | B. Nowak | za ostatnią lekcję": dzień kończy się po 6. lekcji, a nie po 7. */
    @Test fun lessonHeldEarlierInsteadOfTheLastOne() {
        val day = apply(fullDay(sub(thursday, 4, "106", "za ostatnią lekcję", teacher = "Barbara Nowak")))
        assertEquals((0..6).toList(), held(day).map { it.first })
        assertEquals(LocalTime.of(13, 30), SchoolDayEnd.of(day, thursday.atTime(8, 0))!!.end)
        assertEquals(LocalTime.of(13, 30), LiveLesson.content(day, thursday.atTime(7, 0))!!.windowEnd.toLocalTime())
        assertEquals("Lekcja się nie odbywa", SubstitutionDisplay.cancellationLabel(day.last(), day.last().substitution!!))
        assertTrue(TimetableShare.text(thursday, day), "Przeniesiona na 4. lekcję" in TimetableShare.text(thursday, day))
        assertEquals("wpis przy 4. lekcji zostaje", "za ostatnią lekcję", day[4].substitution!!.notes)
        // Eksport do kalendarza jest bez zmian z zastępstw.
        assertEquals((0..7).toList(), CalendarExport.project(MovedLessons.undo(day), listOf(thursday)).map { it.number })
    }

    /** "3 | s. 106 | J. Kowalski | z 0 h lek.": klasa przychodzi na 8:00, a przypomnienie było o 6:55. */
    @Test fun lessonHeldLaterInsteadOfTheFirstOne() {
        val day = apply(fullDay(sub(thursday, 3, "106", "fizyka za 0.lek. Klasa przychodzi do szkoły na 8.00", teacher = "Jan Kowalski")))
        assertEquals((1..7).toList(), held(day).map { it.first })
        assertEquals("Przeniesiona na 3. lekcję", SubstitutionDisplay.headline(day.first().substitution!!))
        val now = thursday.atTime(6, 0)
        assertEquals(thursday.atTime(7, 50), LessonReminders.next(day, now, ReminderSettings(ReminderMode.FIRST, 10))!!.at)
        assertEquals(LocalTime.of(8, 0), TransitCommute.target(day, now)!!.start.toLocalTime())
        assertEquals(1, (WidgetDataLoader.buildState(day, now) as WidgetState.Ready).focus.number)
    }

    /** Wszystkie formy uwag, które szkoła wpisała przez 11 tygodni; zastępca uczy klasę także o innej godzinie tego dnia. */
    @Test fun schoolNamesTheHourInManyWays() {
        for ((notes, teacher, number) in listOf(
            Triple("za ostatnią lekcję; bizn. i zarz.", "Barbara Nowak", 7), Triple("fizyka za ostaatnią lekcję", "B. Nowak", 7),
            Triple("przeniesiona z ostatniej lekcji", "B.Nowak", 7), Triple("Zajęcia przeniesione z lekcji 1.", "Anna Lis", 1),
            Triple("przeniesione z 1h lek.", "Anna Lis", 1), Triple("Zajęcia przełożone z 1 godziny lekcyjnej.", "Anna Lis", 1),
            Triple("Lekcja przeniesiona z I godz. lekcyjnej. Klasa przychodzi do szkoły na godz. 8.55", "Anna Lis", 1),
            Triple("chemia za 1 godz. lekcyjną, cała klasa przychodzi na godz. 9:50", "Anna Lis", 1), Triple("chemia za pierwszą lekcję", "Jan Kowalski", 0),
            Triple("ed. obywatelska z 0 lekcji", "Jan Kowalski", 0), Triple("j. angielski z 0 h lek. sala 204", "Jan Kowalski", 0),
            Triple("godz.wych. z 2 godz. lek.- Klasa przychodzi na godz. 9.50", "Barbara Nowak", 2),
            Triple("bizn. i zarz. z 2 h lek; oddział przychodzi na 3 h lek.", "Barbara Nowak", 2))) {
            assertEquals(notes, listOf(number), notHeld(notes, teacher))
        }
    }

    /** Lekcji, której nie da się wskazać na pewno, aplikacja nie odwołuje: zostaje sama informacja szkoły. */
    @Test fun doubtfulNotesDoNotCancelAnything() {
        for ((notes, teacher) in listOf(
            "za ostatnią lekcję" to "Anna Lis",                                        // ostatnią prowadzi kto inny
            "Za nieobecny oddział nauczyciela z 6 godz.lek." to "Dorota Kos",          // uczy wtedy inną klasę
            "za ostatnią lekcję" to null,
            "z 0 h lek." to "Janina Kowalska", "z 0 h lek." to "Marek Kowalski",       // podobne nazwisko, inny inicjał
            "fizyka - przeniesiona z czwartku z 0 godz. lekcyjnej" to "Jan Kowalski",  // nie wiadomo, z którego tygodnia
            "z piątu z 1 h lek." to "Anna Lis", "syst.oper. - przeniesione ze środy z 0 g. lekcyjnej" to "Jan Kowalski",
            "j.angielski za 5 godz. lek. z 20 grudnia br." to "Jan Kowalski", "za 5 godz. lek. z 20.12.2026" to "Jan Kowalski",
            "za nieobecny oddział na 6 h lek.; chemia" to "Anna Lis",                  // nauczyciel wróci na 6. lekcję
            "łączenie z 1H" to "Anna Lis", "za nieobecny oddział" to "Anna Lis", "z 12 h lek." to "Anna Lis")) {
            assertEquals(notes, emptyList<Int>(), notHeld(notes, teacher))
        }
        assertEquals("wpis przy tej samej lekcji", emptyList<Int>(), notHeld("z 5 h lek.", "Jan Kowalski", at = 5))
    }

    /** Uwaga o jednej grupie albo wpis dla grupy: druga grupa ma swoją lekcję jak zwykle. */
    @Test fun onlyTheGroupOfTheTeacherLosesItsLesson() {
        val english = listOf(group("j.angielski-1/2", "301", "A. Lis"), group("j.angielski-2/2", "204"))
        fun day(groups: List<LessonGroup>, vararg subs: Substitution) = apply(listOf(
            lesson(thursday, 4, "", *subs, groups = listOf(group("informatyka-1/2", teacher = "C. Wilk"), group("informatyka-2/2", teacher = "D. Kos"))),
            lesson(thursday, 6, "", groups = groups)))
        fun numbers(day: List<Lesson>, group: Int) = LessonGroups.filter(day, mapOf("j.angielski" to "$group/2", "informatyka" to "$group/2")).filter(SubstitutionDisplay::takesPlace).map { it.number }
        val note = sub(thursday, 4, "204", "grupa 2/2 angielski przeniesiony z 6h lek; grupa 1/2 świetlica", teacher = "Jan Kowalski")
        val entry = sub(thursday, 4, "204", "za ostatnią lekcję", group = 2, teacher = "Jan Kowalski")
        for (change in listOf(note, entry)) {
            val day = day(english, change)
            assertEquals("Grupa 2 nie ma zajęć (Przeniesiona na 4. lekcję)", SubstitutionDisplay.groupRelease(day.last())!!.description)
            assertEquals(listOf(4, 6), numbers(day, 1))
            assertEquals(listOf(4), numbers(day, 2))
        }
        // Ten sam numer w innym podziale, wspólna lekcja całej klasy i religia części klasy: nie da się wskazać samej grupy.
        for (groups in listOf(listOf(group("j.angielski-2/2"), group("zaj.prakt-2/3", teacher = "A. Lis")), listOf(group("matematyka")),
            listOf(group("matematyka"), group("rel-1/1", teacher = "A. Lis")))) {
            assertEquals("$groups", listOf(4, 6), held(day(groups, entry)).map { it.first })
        }
    }

    /** Dwa wpisy, po jednym dla grupy: "przeniesione z 0h lek." przy obu to przeniesiona lekcja całej klasy. */
    @Test fun bothGroupsHoldTheCommonLessonLater() {
        val halves = listOf(group("informatyka-1/2", teacher = "C. Wilk"), group("informatyka-2/2", teacher = "D. Kos"))
        fun day(vararg subs: Substitution) = held(apply(listOf(lesson(thursday, 0, "fizyka"), lesson(thursday, 4, "", *subs, groups = halves)))).map { it.first }
        val first = sub(thursday, 4, "Okienko dla uczniów", "fizyka z p. Kowalskim - przeniesione z 0h lek.", group = 1)
        val second = sub(thursday, 4, "214", "fizyka z p. Kowalskim, przeniesione z 0h lek.", group = 2, teacher = "Jan Kowalski")
        assertEquals(listOf(4), day(first, second))
        assertEquals("sama druga grupa", listOf(0, 4), day(second))
        assertEquals("druga grupa z inną zmianą", listOf(0, 4), day(sub(thursday, 4, "Zajęcia Świetlicowe", group = 1), second))
        assertEquals("szkoła pisze o całej klasie", listOf(4), day(second.copy(notes = "fizyka za 0 godz. lek. Klasa przychodzi na godz.8.55")))
    }

    /** Kilka zmian jednego dnia. */
    @Test fun severalMovesOnOneDay() {
        val last = sub(thursday, 2, "106", "za ostatnią lekcję", teacher = "Anna Lis")
        val beforeLast = sub(thursday, 3, "106", "za ostatnią lekcję", teacher = "Barbara Nowak")
        assertEquals("dwie ostatnie", listOf(6, 7), notHeld(apply(fullDay(last, beforeLast))))
        // Szkoła sama odwołała ostatnią lekcję zastępcy: uwagi mówią o niej, a nie o poprzedniej z tym samym nauczycielem.
        val pair = listOf(lesson(thursday, 3, "historia", sub(thursday, 3, "106", "za ostatnią lekcję", teacher = "Jan Kowalski")), lesson(thursday, 6, "fizyka"),
            lesson(thursday, 7, "fizyka", sub(thursday, 7, "przeniesiona na 22.10.2026 (3)")))
        assertEquals(listOf(3, 6), held(apply(pair)).map { it.first })
        // Koniec dnia odwołany z innego powodu: "ostatnia" to ta, na której klasa by skończyła.
        assertEquals(listOf(6, 7), notHeld(apply(fullDay(last, sub(thursday, 7, "Uczniowie zwolnieni do domu")))))
        // W zwolnione miejsce trafia lekcja z innej godziny.
        val chain = apply(fullDay(sub(thursday, 4, "106", "przeniesione z 1h lek.", teacher = "Anna Lis"), sub(thursday, 7, "przeniesiona na 22.10.2026 (1)")))
        assertEquals("Przeniesiona z 7. lekcji", chain[1].note)
        assertEquals((0..6).toList(), held(chain).map { it.first })
    }
}
