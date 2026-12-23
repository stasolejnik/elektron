package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Zdania w informacji szkoły, które aplikacja czytała odwrotnie albo pomijała. Zdania ułożone, nie ze strony szkoły. */
class NoticeSentencesTest {
    private val tuesday = LocalDate.of(2026, 12, 1)
    private val thursday = LocalDate.of(2026, 12, 3)
    private val friday = LocalDate.of(2026, 12, 4)

    /** Lekcje 1-8 od 8:00, po 45 minut, przerwy po 10 minut. */
    private fun plan(date: LocalDate) = (1..8).map { n ->
        val from = LocalTime.of(8, 0).plusMinutes(55L * (n - 1))
        Lesson("l$n", "o1", "1A", date, DayOfWeek.entries.first { it.name.startsWith(if (date == tuesday) "WTO" else if (date == thursday) "CZW" else "PI") },
            n, from, from.plusMinutes(45), listOf(LessonGroup("mat", "Ko", null, "J.Kowalski", "105", null, null, null)), null, null)
    }

    private fun heldLessons(notice: String, date: LocalDate = tuesday) =
        ShortenedLessons.apply(plan(date), mapOf(date to notice)).filter(SubstitutionDisplay::takesPlace).map { it.number }

    private fun changedHours(notice: String, date: LocalDate) =
        ShortenedLessons.apply(plan(date), mapOf(date to notice)).any { it.shortened?.timesChanged == true }

    /** Odwołany jest początek dnia, więc lekcje od 10:00 (nr 4: 10:45) się odbywają. Oczekiwane: żadna z nich nie jest zawieszona. */
    @Test fun lessonsCancelledUntilAnHourDoNotSuspendTheRestOfTheDay() {
        val wrong = listOf("Zajęcia do godz. 10:00 odwołane.", "Zajęcia do 3 lekcji odwołane.",
            "Z powodu awarii ogrzewania zajęcia do godz. 9:40 odwołane.", "Zajęcia do 3 lekcji nie odbędą się.",
            "Zajęcia do godz. 10:00 są dziś odwołane.", "Odwołane zajęcia do godz. 10:00.")
            .associateWith { notice -> heldLessons(notice).filter { it >= 4 } }.filterValues { it != listOf(4, 5, 6, 7, 8) }
        assertEquals("informacje, po których aplikacja odwołuje resztę dnia", emptyMap<String, List<Int>>(), wrong)
    }

    /** Zawieszenie z końcem ("od 8:00 do 10:00") nie trwa do końca dnia. Dla numerów lekcji ("od 5 do 7 lekcji") aplikacja nic nie zawiesza. */
    @Test fun suspensionWithAnEndDoesNotLastUntilTheEndOfTheDay() {
        for (notice in listOf("Zajęcia zawieszone od godz. 8:00 do godz. 10:00.", "Zajęcia zawieszone od 8:00 - 10:00.",
            "Od godz. 8:00 zajęcia zawieszone do godz. 10:00.", "Zajęcia odwołane od 1 lekcji do 3 lekcji."))
            assertTrue(notice, heldLessons(notice).containsAll(listOf(4, 5, 6, 7, 8)))
        // "Do odwołania" i "do końca dnia" to nie koniec zawieszenia.
        assertEquals(emptyList<Int>(), heldLessons("Zajęcia zawieszone od godz. 8:00 do odwołania."))
        assertEquals(listOf(1, 2, 3, 4), heldLessons("Zajęcia odwołane od 5 lekcji do końca dnia."))
    }

    /** Zajęcia, które trwają do podanej godziny albo lekcji, nadal kończą dzień. */
    @Test fun lessonsLastingUntilAnHourStillEndTheDay() {
        for (notice in listOf("Zajęcia do 5 lekcji.", "Zajęcia trwają do 5 lekcji.", "Zajęcia do 5 lekcji, od 6 lekcji odwołane.",
            "Lekcje odbędą się do godz. 12:30, potem zawieszone."))
            assertEquals(notice, listOf(1, 2, 3, 4, 5), heldLessons(notice))
    }

    /** Szkoła odwołuje skrócenie. Oczekiwane: zwykłe godziny. */
    @Test fun noticeCallingOffTheShortenedPlanKeepsRegularHours() {
        val wrong = listOf("Skrócony plan zajęć nie obowiązuje. Lekcje według zwykłego planu.", "Odwołujemy skrócone lekcje.",
            "Lekcje skrócone odwołane.", "Rezygnujemy ze skróconych lekcji.",
            "Skrócony plan zajęć dziś nie obowiązuje.").filter { changedHours(it, tuesday) }
        assertEquals("informacje, po których aplikacja skraca lekcje", emptyList<String>(), wrong)
    }

    /** "Nie odwołujemy" i odwołanie tylko dla części klas nie przywracają zwykłych godzin całej szkole. */
    @Test fun shortenedPlanStaysWhenOnlyAPartOfTheSchoolIsExcluded() {
        assertTrue(changedHours("Nie odwołujemy skróconych lekcji.", tuesday))
        val day = ShortenedLessons.detect("Skrócone lekcje. Skrócony plan nie obowiązuje klas piątych.", tuesday)!!
        assertTrue(day.shortened)
        assertEquals("nie wiadomo, kogo dotyczy - godziny niepotwierdzone", null, day.times)
    }

    /** Zakres dni i "Dzień Środowiska", który nie jest środą. */
    @Test fun weekdayRangeAndWordsLikeWeekdays() {
        assertTrue(changedHours("Od poniedziałku do środy lekcje skrócone.", tuesday))
        assertTrue(!changedHours("Od poniedziałku do środy lekcje skrócone.", friday))
        assertTrue(changedHours("Światowy Dzień Środowiska - lekcje skrócone do 30 minut.", friday))
        assertTrue(!changedHours("W środę lekcje skrócone do 30 minut.", tuesday))
    }

    /** Dwa dni w jednym zdaniu. Oczekiwane: skrócone godziny w dniu, którego dotyczy informacja. */
    @Test fun twoWeekdaysInOneSentenceDoNotHideTheShortenedDay() {
        assertEquals("w czwartek i w piątek", listOf(true, true),
            listOf(thursday, friday).map { changedHours("W czwartek i piątek lekcje skrócone do 30 minut.", it) })
    }

    /** "Po piątej lekcji" to numer lekcji, a nie piątek. Oczekiwane: skrócone godziny także we wtorek. */
    @Test fun ordinalLessonNumberIsNotAWeekday() {
        assertTrue("skrócone godziny we wtorek", changedHours("Lekcje skrócone do 30 minut, a po piątej lekcji apel w auli.", tuesday))
    }

    /** Ten sam szyk zdania działa z numerem lekcji, a z godziną nie. Oczekiwane: lekcje od 11:40 (nr 5) są zawieszone w obu zapisach. */
    @Test fun suspensionHourRightAfterTheWordLessonsIsRecognised() {
        assertEquals("z numerem lekcji", listOf(1, 2, 3, 4), heldLessons("Zajęcia od 5 lekcji zostają zawieszone."))
        assertEquals("z godziną", listOf(1, 2, 3, 4), heldLessons("Zajęcia od godz. 11:40 zostają zawieszone."))
    }

    /** Kontrola: zwykłe informacje działają. */
    @Test fun ordinaryNoticesStillWork() {
        assertTrue(changedHours("Lekcje skrócone do 30 minut.", tuesday))
        assertEquals(listOf(1, 2, 3), heldLessons("Od godz. 10:00 zajęcia zostają zawieszone."))
        assertTrue(!changedHours("Lekcje nie są dziś skrócone.", tuesday))
    }
}
