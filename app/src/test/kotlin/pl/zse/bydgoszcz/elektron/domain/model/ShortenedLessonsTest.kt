package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ShortenedLessonsTest {

    @Test fun suspensionAppliesAtStartAfterChangingTheHours() {
        val date = LocalDate.of(2026, 12, 22)
        fun lesson(n: Int) = Lesson("l$n", "o1", "1A", date, DayOfWeek.WTOREK, n,
            LocalTime.of(13, 40), LocalTime.of(14, 25), emptyList(), null, null)
        val message = "Jutro obowiązuje skrócony plan zajęć. O godz. 11:45 zajęcia zostają zawieszone."
        val (before, after) = ShortenedLessons.apply(listOf(lesson(7), lesson(8)), mapOf(date to message))
        assertEquals(LocalTime.of(11, 45), before.timeTo)
        assertTrue(SubstitutionDisplay.takesPlace(before))
        assertFalse(SubstitutionDisplay.takesPlace(after))
        val regular = ShortenedLessons.detect("Zajęcia zawieszone od godz. 12:00.")!!
        assertFalse(regular.isSuspended(5, LocalTime.of(11, 59)))
        assertTrue(regular.isSuspended(6, LocalTime.NOON))
        assertEquals(LocalTime.of(10, 35), ShortenedLessons.detect("Zajęcia do godz. 10.35.")?.suspendedAt)
    }

    @Test fun onlyAnUnambiguousSuspensionChangesTheDay() {
        assertNull(ShortenedLessons.detect("Zajęcia nie są zawieszone od godz. 12:00."))
        assertNull(ShortenedLessons.detect("Dla klasy 1A zajęcia zawieszone od godz. 12:00."))
        assertNull(ShortenedLessons.detect("W piątek o godz. 12:00 zajęcia zawieszone.", thursday))
        assertNull(ShortenedLessons.detect("O godz. 12:00 zebranie zostaje odwołane."))
        assertNull(ShortenedLessons.detect("Zajęcia zawieszone od godz. 24:80."))
        assertNull(ShortenedLessons.detect("Zajęcia zawieszone od 10.11.2026."))
        for (text in listOf("Zajęcia zawieszone od 5 lekcji.", "Od 5. lekcji zajęcia zawieszone.")) {
            val day = ShortenedLessons.detect("$text Lekcje nie są skrócone.")!!
            assertFalse(day.shortened)
            assertEquals(5, day.suspendedFrom)
        }
    }

    @Test fun schoolSchedulesAndFreeRoomsShareTheSameBellsWithoutChangingOtherDays() {
        val bells = (1..8).associateWith { LocalTime.of(7 + it, 0) to LocalTime.of(7 + it, 45) }
        val slots = bells.keys.map { ScheduleLesson(2, it, "mat", emptyList(), null, null, null, null) }
        val day = ShortenedLessons.detect("Lekcje skrócone. Zajęcia do godz. 11:45.")!!
        for (kind in SchoolSchedule.Kind.entries) {
            val original = SchoolSchedule("test", kind, "", null, bells, slots)
            val shown = original.forDay(day)
            assertEquals(day.activeBells(bells), shown.bells)
            assertEquals(school[2], shown.bells[2])
            assertEquals(7, shown.day(2).last().number)
            assertNull(shown.bells[8])
            assertSame(original, original.forDay(null))
            assertEquals(8, original.day(2).last().number)
        }
    }


    private val school = ShortenedLessons.SCHOOL_TIMES

    @Test fun realNoticeUsesTheSchoolShortenedScheduleAndSuspendsLaterLessons() {
        val text = "We wtorek obchodzimy Dzień Edukacji Narodowej.\nW związku z tym zajęcia będą odbywały się według " +
            "skróconego rozkładu oraz zostaną zawieszone od 9h lekcyjnej (czyli od 12:20).\nSkrócony plan zajęć:"
        val day = ShortenedLessons.detect(text)!!
        assertSame(school, day.times)
        assertEquals(9, day.suspendedFrom)
        assertTrue(day.shortened)
        assertEquals(LocalTime.of(8, 15) to LocalTime.of(8, 45), school[2])
        assertEquals(13, school.size)
    }

    @Test fun thirtyMinutesMatchesTheSchoolScheduleOtherLengthsOnlyMarkTheDay() {
        assertSame(school, ShortenedLessons.detect("Jutro lekcje skrócone do 30 minut.")!!.times)
        assertSame(school, ShortenedLessons.detect("Lekcje będą skrócone (30 min).")!!.times)
        val twenty = ShortenedLessons.detect("W piątek lekcje skrócone do 20 minut.")!!
        assertNull(twenty.times)
        assertTrue(twenty.shortened)
    }

    @Test fun onlySomeClassesOnlyMarkTheDay() {
        assertNull(ShortenedLessons.detect("Lekcje skrócone dla klas pierwszych.")!!.times)
        assertNull(ShortenedLessons.detect("Klasy 1A i 2B - lekcje skrócone.")!!.times)
    }

    @Test fun negationsAndUnrelatedNoticesAreIgnored() {
        assertNull(ShortenedLessons.detect("Lekcje nie będą skrócone, zajęcia według zwykłego planu."))
        val friday = LocalDate.of(2026, 12, 18)
        assertNull(ShortenedLessons.detect("Przypominamy, że w piątek nie będzie skróconych lekcji.", friday))
        assertNull(ShortenedLessons.detect("Lekcje nie będą jednak skrócone.", friday))
        assertNull(ShortenedLessons.detect("Zbiórka krwi w auli od 9:00. Zapraszamy!"))
        assertNull(ShortenedLessons.detect(""))
        assertNull(ShortenedLessons.detect(null))
    }

    @Test fun sentencesAboutAnotherDayDoNotChangeThisDay() {
        val thursday = LocalDate.of(2026, 12, 17)
        assertNull(ShortenedLessons.detect("W piątek lekcje skrócone do 30 minut.", thursday))
        assertNull(ShortenedLessons.detect("18.12.2026 lekcje skrócone.", thursday))
        assertNull(ShortenedLessons.detect("Lekcje skrócone 23.12.", thursday))
        assertSame(school, ShortenedLessons.detect("W czwartek lekcje skrócone.", thursday)!!.times)
        assertSame(school, ShortenedLessons.detect("17.12.2026 lekcje skrócone, koniec o 12.20.", thursday)!!.times)
        // Prawdziwa informacja pod wtorkiem 13.10.2026 ("We wtorek ...", "od 12:20").
        val tuesday = LocalDate.of(2026, 10, 13)
        val real = "We wtorek obchodzimy Dzień Edukacji Narodowej. W związku z tym zajęcia będą odbywały się według " +
            "skróconego rozkładu oraz zostaną zawieszone od 9h lekcyjnej (czyli od 12:20)."
        assertEquals(9, ShortenedLessons.detect(real, tuesday)!!.suspendedFrom)
        assertSame(school, ShortenedLessons.detect(real, tuesday)!!.times)
    }

    @Test fun timesWrittenInTheNoticeWin() {
        val text = "Lekcje skrócone:\n1. 8:00-8:25\n2. 8:30-8:55\n3. 9:00-9:25\n4. 9:30-9:55"
        val times = ShortenedLessons.detect(text)!!.times!!
        assertEquals(LocalTime.of(8, 30) to LocalTime.of(8, 55), times[2])
        assertEquals(4, times.size)
        // Pomieszana kolejność godzin - niepewne, zostaje rozkład szkoły.
        assertSame(school, ShortenedLessons.detect("Lekcje skrócone:\n1. 9:00-9:25\n2. 8:30-8:55\n3. 8:00-8:25")!!.times)
    }

    @Test fun suspensionWithoutShortening() {
        val day = ShortenedLessons.detect("Z powodu awarii zajęcia odwołane od 7 lekcji.")!!
        assertFalse(day.shortened)
        assertNull(day.times)
        assertEquals(7, day.suspendedFrom)
        assertEquals(6, ShortenedLessons.detect("Zajęcia do 5 lekcji, potem apel.")!!.suspendedFrom)
        assertNull("tylko część klas", ShortenedLessons.detect("Klasy 3A i 3B zwolnione od 5 lekcji."))
    }

    @Test fun applyChangesTimesKeepsRegularOnesAndMarksSuspendedLessons() {
        val date = LocalDate.of(2026, 10, 13)
        fun lesson(n: Int, from: String, to: String) = Lesson("o3|$n", "o3", "1D", date, DayOfWeek.WTOREK, n,
            LocalTime.parse(from), LocalTime.parse(to), emptyList(), null, null)
        val other = lesson(2, "08:55", "09:40").copy(date = date.plusDays(1))
        val lessons = listOf(lesson(2, "08:55", "09:40"), lesson(9, "15:40", "16:25"), other)
        val notice = "Zajęcia będą odbywały się według skróconego rozkładu oraz zostaną zawieszone od 9h lekcyjnej."
        val (second, ninth, untouched) = ShortenedLessons.apply(lessons, mapOf(date to notice))

        assertEquals(LocalTime.of(8, 15) to LocalTime.of(8, 45), second.timeFrom to second.timeTo)
        assertEquals(LocalTime.of(8, 55), second.shortened!!.regularFrom)
        assertTrue(second.shortened!!.timesChanged && !second.shortened!!.suspended)
        assertTrue(SubstitutionDisplay.takesPlace(second))
        assertTrue(ninth.shortened!!.suspended)
        assertFalse(SubstitutionDisplay.takesPlace(ninth))
        assertSame("inny dzień bez zmian", other, untouched)
        assertEquals(LocalTime.of(8, 55), second.regular().timeFrom)
        assertNull(second.regular().shortened)
        assertEquals("Lekcja skrócona (informacja szkoły)", ShortenedLessons.label(second.shortened!!))
        assertEquals("Zajęcia zawieszone (informacja szkoły)", ShortenedLessons.label(ninth.shortened!!))
    }

    @Test fun uncertainDayKeepsTimesButIsMarked() {
        val date = LocalDate.of(2026, 12, 18)
        val lesson = Lesson("o3|1", "o3", "1D", date, DayOfWeek.PIATEK, 1, LocalTime.of(8, 0), LocalTime.of(8, 45), emptyList(), null, null)
        val marked = ShortenedLessons.apply(listOf(lesson), mapOf(date to "Lekcje skrócone do 25 minut.")).single()
        assertEquals(LocalTime.of(8, 0), marked.timeFrom)
        assertTrue(marked.shortened!!.uncertain)
        assertEquals("Lekcje skrócone - godziny w informacji szkoły", ShortenedLessons.label(marked.shortened!!))
    }

    // Raport 02.12.2026 (B6-B8): informacje szkoły odczytywane błędnie.
    private val thursday = LocalDate.of(2026, 12, 3)

    @Test fun negationAboutAnotherDayDoesNotCancelThisDay() {
        val day = ShortenedLessons.detect("Lekcje skrócone do 30 minut. W piątek lekcje nie będą skrócone.", thursday)
        assertSame(ShortenedLessons.SCHOOL_TIMES, day!!.times)
        assertNull(ShortenedLessons.detect("Lekcje nie będą skrócone.", thursday))
    }

    @Test fun clockTimeIsNotALessonNumber() {
        assertNull(ShortenedLessons.detect("Zajęcia odwołane od 9.40.", thursday)?.suspendedFrom)
        assertNull(ShortenedLessons.detect("Zajęcia do 10.35.", thursday)?.suspendedFrom)
        assertEquals(9, ShortenedLessons.detect("Zajęcia odwołane od 9h lekcyjnej.", thursday)?.suspendedFrom)
        assertEquals(6, ShortenedLessons.detect("Zajęcia do 5 lekcji.", thursday)?.suspendedFrom)
    }

    @Test fun allClassesIsNotPartOfTheSchool() {
        assertSame(ShortenedLessons.SCHOOL_TIMES, ShortenedLessons.detect("Dla wszystkich klas lekcje skrócone do 30 minut.", thursday)!!.times)
        assertNull(ShortenedLessons.detect("Dla klas pierwszych lekcje skrócone do 30 minut.", thursday)!!.times)
    }

    @Test fun suspensionMustBeAffirmativeAndSchoolWide() {
        assertNull(ShortenedLessons.detect("Zajęcia nie są odwołane od 1 lekcji."))
        assertNull(ShortenedLessons.detect("1a - zajęcia odwołane od 1 lekcji."))
        assertEquals(0, ShortenedLessons.detect("Zajęcia odwołane od 0 lekcji.")?.suspendedFrom)
        assertEquals(3, ShortenedLessons.detect("Zajęcia odwołane od 3h lekcyjnej.")?.suspendedFrom)
    }

    @Test fun partialNoticeNeverChangesSchoolHours() {
        assertNull(ShortenedLessons.detect("Lekcje skrócone dla klasy 1A:\n1. 8:00-8:25\n2. 8:30-8:55\n3. 9:00-9:25")!!.times)
        assertNull(ShortenedLessons.detect("Lekcje skrócone dla klas pierwszych od 2 godziny lekcyjnej.")!!.times)
    }

    @Test fun ordinalPeriodDoesNotSplitTheNotice() {
        assertEquals(6, ShortenedLessons.detect("Zajęcia zawieszone od 6. godziny lekcyjnej.")?.suspendedFrom)
        assertEquals(4, ShortenedLessons.detect("Zajęcia trwają do 3. lekcji włącznie.")?.suspendedFrom)
        assertEquals(5, ShortenedLessons.detect("Uczniowie są zwolnieni do domu po 4. lekcji.")?.suspendedFrom)
        assertNull(ShortenedLessons.detect("Uczniowie klasy 2A są zwolnieni do domu po 4. lekcji."))
        assertNull(ShortenedLessons.detect("Uczniowie nie są zwolnieni po 4. lekcji."))
    }

    @Test fun noticeAboutSomePupilsOrOneSubjectDoesNotSuspendTheSchool() {
        for (text in listOf(
            "Uczniowie oddający krew zwolnieni z zajęć od 4 lekcji.",
            "Uczniowie, którzy nie uczestniczą w wycieczce, zwolnieni od 6 lekcji.",
            "Informujemy, że uczniowie biorący udział w zawodach są zwolnieni od 3 lekcji.",
            "Uczestnicy olimpiady są zwolnieni od 3 lekcji.",
            "Wszyscy maturzyści zwolnieni od 4 lekcji.",
            "Od 5. lekcji zajęcia odwołane dla uczestników konkursu.",
            "Zajęcia odwołane od 5 lekcji oprócz zajęć praktycznych.",
            "Zajęcia z informatyki odwołane od 5 lekcji.",
            "Od 5 lekcji odwołane są zajęcia z informatyki.",
            "Odwołane zajęcia od 5 lekcji: informatyka, WF.",
            "Kółko matematyczne odwołane od 8 lekcji.",
            "Kółko matematyczne - zajęcia odwołane od 8 lekcji.",
            "Dodatkowe zajęcia do 8 lekcji.",
            "Zajęcia SKS odwołane od godz. 14:30.",
            "SKS: zajęcia odwołane od godz. 14:30.",
            "Zajęcia świetlicowe odwołane od 8 lekcji.",
            "Konsultacje - zajęcia odwołane od 8 lekcji.",
            "Zajęcia dyrektora odwołane od 5 lekcji.",
            "W CKP zajęcia odwołane od 5 lekcji.",
            "Informujemy, że dodatkowe zajęcia odwołane od 8 lekcji.",
            "Z powodu zawodów wybrani uczniowie zwolnieni od 4 lekcji.",
            "Dzień Sportu - zajęcia SKS odwołane od 8 lekcji.",
            "Decyzją dyrektora nie są odwołane zajęcia od 5 lekcji."
        )) assertNull(text, ShortenedLessons.detect(text, thursday))
        // Część uczniów w jednym zdaniu z informacją dla wszystkich.
        assertEquals(7, ShortenedLessons.detect("Uczniowie oddający krew zwolnieni od 3 lekcji, zajęcia odwołane od 7 lekcji.", thursday)?.suspendedFrom)
        val some = ShortenedLessons.detect("Lekcje skrócone do 30 minut dla maturzystów.", thursday)!!
        assertNull("godzin całej szkoły nie zmieniamy", some.times)
    }

    @Test fun generalWordsAndReasonsDoNotHideASchoolWideSuspension() {
        for ((text, from) in listOf(
            "Zajęcia odwołane od 7 lekcji z powodu awarii ogrzewania w pracowniach." to 7,
            "Zajęcia z powodu awarii wodociągu odwołane od 5 lekcji." to 5,
            "Awaria ogrzewania - zajęcia odwołane od 5 lekcji." to 5,
            "W związku z Dniem Otwartym dla kandydatów zajęcia odwołane od 5 lekcji." to 5,
            "W czwartek, 3 grudnia, wszystkie zajęcia lekcyjne zostają odwołane od 5 godziny lekcyjnej decyzją Dyrektora Szkoły." to 5,
            "Od 5 lekcji odwołane są wszystkie zajęcia." to 5,
            "Zajęcia dla wszystkich klas odwołane od 5 lekcji." to 5,
            "Wszystkie klasy mają zajęcia do 5 lekcji." to 6,
            "Rada Pedagogiczna - zajęcia do 5 lekcji." to 6,
            "Uwaga: zajęcia odwołane od 5 lekcji i uczniowie idą do domu." to 5,
            "Wszyscy uczniowie zwolnieni do domu po 5 lekcji." to 6,
            "Uczniowie zwolnieni z zajęć od 4 lekcji." to 4,
            "Lekcje skrócone do 30 minut, zawieszone od 9 lekcji." to 9,
            "Ze względów organizacyjnych zajęcia odwołane od 5 lekcji." to 5,
            "Uprzejmie informujemy, że zajęcia zostają odwołane od 5 lekcji." to 5,
            "Dyrektor Zespołu Szkół Elektronicznych informuje, że zajęcia odwołane od 5 lekcji." to 5,
            "Zgodnie z zarządzeniem dyrektora zajęcia odwołane od 5 lekcji." to 5,
            "Dzień Otwarty - zajęcia do 5 lekcji." to 6,
            "Zajęcia odwołane od 6 lekcji - wywiadówka." to 6,
            "W Dniu Edukacji Narodowej zajęcia do 4 lekcji." to 5,
            "Konferencja klasyfikacyjna: zajęcia do 4 lekcji." to 5,
            "Zajęcia będą trwały do 5 lekcji." to 6,
            "W tym dniu zajęcia trwają tylko do 6 lekcji." to 7
        )) assertEquals(text, from, ShortenedLessons.detect(text, thursday)?.suspendedFrom)
        for (reason in listOf("W związku z Dniem Otwartym dla kandydatów", "Z powodu klasyfikacyjnego posiedzenia rady"))
            assertSame(reason, school, ShortenedLessons.detect("$reason lekcje skrócone do 30 minut.", thursday)!!.times)
    }

    private val wednesday = LocalDate.of(2026, 11, 18)

    @Test fun dateInWordsWithoutYearOrWithAbbreviationIsAnotherDay() {
        for (text in listOf(
            "Dnia 20 listopada zajęcia odwołane od 5 lekcji.",
            "Zajęcia w dniu 20.11 odwołane od 5 lekcji.",
            "Dnia 20.11.2026 r. zajęcia odwołane od 5 lekcji.",
            "Dnia 20.11.2026r. zajęcia odwołane od 5 lekcji.",
            "20 listopada br. zajęcia odwołane od 5 lekcji.",
            "W dn. 20.11.26 zajęcia odwołane od 5 lekcji.",
            "Dnia 14.10 zajęcia odwołane od 5 lekcji.",
            "W dniach 19-20 listopada zajęcia odwołane od 5 lekcji.",
            "Od 23 listopada lekcje skrócone do 30 minut.",
            "Od 4 stycznia lekcje skrócone do 30 minut.",
            "Zajęcia odwołane od 20.11."
        )) assertNull(text, ShortenedLessons.detect(text, wednesday))
        val today = ShortenedLessons.detect("Lekcje skrócone do 30 minut. Dnia 20 listopada lekcje nie będą skrócone.", wednesday)
        assertSame("zaprzeczenie o innym dniu", school, today!!.times)
    }

    @Test fun datesRangesAndListsCoverThisDay() {
        for (text in listOf(
            "Dnia 18 listopada zajęcia odwołane od 5 lekcji.",
            "Dnia 18.11.2026 r. zajęcia odwołane od 5 lekcji.",
            "W środę, 18 listopada 2026 r., zajęcia odwołane od 5 lekcji.",
            "W dniach 18-20 listopada zajęcia odwołane od 5 lekcji.",
            "W dniach 16.11 - 20.11.2026 r. zajęcia odwołane od 5 lekcji.",
            "Od 16 do 20 listopada zajęcia odwołane od 5 lekcji.",
            "18 i 19 listopada zajęcia odwołane od 5 lekcji.",
            "Od 16 listopada zajęcia odwołane od 5 lekcji.",
            "Zajęcia odwołane od 5 lekcji, odpracujemy je 28 listopada.",
            "Rada odbędzie się 25.11.2026 r. Zajęcia odwołane od 5 lekcji."
        )) assertEquals(text, 5, ShortenedLessons.detect(text, wednesday)?.suspendedFrom)
        // Bez słowa "dnia" i roku "12.10" to dalej godzina, a "18.11" data.
        assertEquals(LocalTime.of(12, 10), ShortenedLessons.detect("Zajęcia zawieszone od 12.10.", wednesday)?.suspendedAt)
        assertNull(ShortenedLessons.detect("Zajęcia zawieszone od 18.11.", wednesday))
        // Nazwa święta to nie termin.
        assertSame(school, ShortenedLessons.detect("Z okazji 11 listopada lekcje skrócone do 30 minut.", LocalDate.of(2026, 11, 10))!!.times)
    }
}
