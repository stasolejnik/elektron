package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SchoolNoticesTest {
    private val friday = LocalDate.of(2026, 10, 16)
    private val saturday = friday.plusDays(1)
    private val monday = LocalDate.of(2026, 10, 19)
    private fun lesson(date: LocalDate, from: String, to: String) =
        Lesson("$date-$from", "o3", "1D", date, DayOfWeek.PIATEK, 1, LocalTime.parse(from), LocalTime.parse(to), emptyList(), null, null)
    private val lessons = listOf(lesson(friday, "08:00", "08:45"), lesson(friday, "08:55", "09:40"))
    private val notices = mapOf(friday to SchoolNotice("Oddawanie krwi"), monday to SchoolNotice("Apel"))

    @Test fun duringLessonDaysShowsToday() {
        assertEquals(friday to SchoolNotice("Oddawanie krwi"), SchoolNotices.forDashboard(notices, lessons, friday.atTime(9, 0), monday))
    }

    @Test fun afterLessonsShowsNextLessonDay() {
        assertEquals(monday to SchoolNotice("Apel"), SchoolNotices.forDashboard(notices, lessons, friday.atTime(10, 0), monday))
        assertNull(SchoolNotices.forDashboard(mapOf(friday to SchoolNotice("x")), lessons, friday.atTime(10, 0), monday))
    }

    @Test fun dayWithoutLessonsShowsTodayThenNext() {
        assertEquals(monday to SchoolNotice("Apel"), SchoolNotices.forDashboard(notices, lessons, saturday.atTime(10, 0), monday))
        assertEquals(saturday to SchoolNotice("Dzień otwarty"), SchoolNotices.forDashboard(notices + (saturday to SchoolNotice("Dzień otwarty")), lessons, saturday.atTime(10, 0), monday))
    }

    @Test fun freedLastLessonsEndTheDayEarlier() {
        val freed = lessons.mapIndexed { i, l -> if (i == 1) l.copy(substitution = Substitution("s", friday, 2, "1D", null,
            "Uczniowie zwolnieni do domu", null, null, "X")) else l }
        assertEquals(monday to SchoolNotice("Apel"), SchoolNotices.forDashboard(notices, freed, friday.atTime(9, 0), monday))
    }

    @Test fun nothingWithoutNotices() {
        assertNull(SchoolNotices.forDashboard(emptyMap(), lessons, friday.atTime(9, 0), monday))
    }

    @Test fun notifyOnlyAboutNewOrChangedTextFromToday() {
        val today = LocalDate.of(2026, 10, 26)
        val before = mapOf(today to SchoolNotice("Apel"), today.plusDays(1) to SchoolNotice("Bez zmian"))
        val after = mapOf(today.minusDays(1) to SchoolNotice("Wczoraj"), today to SchoolNotice("Apel o 12:00"),
            today.plusDays(1) to SchoolNotice("Bez zmian ", updated = "15:30"), today.plusDays(2) to SchoolNotice("", images = listOf("https://zse.edu.bydgoszcz.pl/a.png")),
            today.plusDays(3) to SchoolNotice("Nowa"))
        assertEquals(listOf(today, today.plusDays(3)), SchoolNotices.toNotify(before, after, today).map { it.first })
    }

    /** Prawdziwa informacja z 03.11.2026: "Uwaga! Od 0h lek. do 5h lek. zamiana sal pc2 <-> pc5". */
    @Test fun asciiArrowsAreShownAsArrows() {
        assertEquals("Uwaga! Od 0h lek. do 5h lek. zamiana sal pc2 ↔ pc5",
            SchoolNotice("Uwaga! Od 0h lek. do 5h lek. zamiana sal pc2 <-> pc5").displayText)
        assertEquals("sala 12 → sala 15, 3 ← 4", SchoolNotice("sala 12 -> sala 15, 3 <- 4").displayText)
    }

    /** Poprawka samego zapisu (wielkość liter, podział linii) nie jest nową informacją - bez powtórnego powiadomienia. */
    @Test fun rewordingOnlyTheFormatDoesNotNotifyAgain() {
        val today = LocalDate.of(2026, 12, 8)
        val before = mapOf(today to SchoolNotice("Uwaga:\nKlasa 5H+5J odbywają lekcje wg planu 5H1."))
        assertTrue(SchoolNotices.toNotify(before, mapOf(today to SchoolNotice("UWAGA:  Klasa 5H+5J odbywają lekcje wg planu 5H1.")), today).isEmpty())
        assertEquals(1, SchoolNotices.toNotify(before, mapOf(today to SchoolNotice("UWAGA: Klasa 5H+5J odbywają lekcje wg planu 5H.")), today).size)
    }

    @Test fun linesNamingClassesAreShownOnlyToThoseClasses() {
        // Informacja szkoły z 17.12.2026: każda linia o innych klasach.
        val notice = SchoolNotice(listOf(
            "Klasa 4d na wycieczce - uczniowie nieuczestniczący w wycieczce przychodzą na zajęcia z klasą 4e",
            "Klasa 3d na wycieczce - uczniowie nieuczestniczący w wycieczce przychodzą na zajęcia z klasą 3a",
            "Oddawanie krwi w sali 12"
        ).joinToString("\n"), updated = "Publikacja: środa godz. 18:22")
        val mentioned = { line: String -> Regex("(?<![\\p{L}\\d])([1-5]\\p{L})(?![\\p{L}\\d])").findAll(line).map { it.value.uppercase() }.toList() }
        assertEquals("Oddawanie krwi w sali 12", SchoolNotices.forClass(notice, "1D", mentioned).text)
        assertEquals(notice.text.lines().let { "${it[0]}\n${it[2]}" }, SchoolNotices.forClass(notice, "4e", mentioned).text)
        // Same linie o innych klasach - nic do pokazania (karta znika), godzina publikacji zostaje.
        val trips = SchoolNotice(notice.text.lines().take(2).joinToString("\n"), updated = notice.updated)
        val forOther = SchoolNotices.forClass(trips, "1D", mentioned)
        assertFalse(forOther.hasContent)
        assertEquals(notice.updated, forOther.updated)
        // Bez wybranej klasy - całość.
        assertEquals(notice, SchoolNotices.forClass(notice, null, mentioned))
    }

    /** 30.11.2026 szkoła dopisała samotny znak ">" w osobnej linii - ta sama treść, bez drugiego powiadomienia. */
    @Test fun punctuationAloneIsNotANewNotice() {
        val today = LocalDate.of(2026, 11, 30)
        val before = mapOf(today to SchoolNotice("Klasy pierwsze: zbiórka o godz. 10:30 w auli"))
        assertTrue(SchoolNotices.toNotify(before, mapOf(today to SchoolNotice("Klasy pierwsze: zbiórka o godz. 10.30 w auli.\n>")), today).isEmpty())
        assertEquals(1, SchoolNotices.toNotify(before, mapOf(today to SchoolNotice("Klasy pierwsze: zbiórka o godz. 10:45 w auli")), today).size)
        assertTrue(SchoolNotices.toNotify(emptyMap(), mapOf(today to SchoolNotice(">")), today).isEmpty())
    }
}
