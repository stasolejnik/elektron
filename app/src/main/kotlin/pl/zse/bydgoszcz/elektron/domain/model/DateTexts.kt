package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Jednolity zapis dat w interfejsie: "03.11", "03.11.2026", "dziś, 12:49", "jutro, 07:50". */
object DateTexts {
    private val PL = Locale.forLanguageTag("pl-PL")
    val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")
    val FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    /** Godziny lekcji: "08:55-09:40", bez przerwy wiersza po łączniku (U+2060, jak w [Rooms.label]). */
    fun hours(from: LocalTime, to: LocalTime): String = "${from.format(TIME)}-\u2060${to.format(TIME)}"

    /** Minione chwile ("Sprawdzono …"): dziś sama godzina, potem "wczoraj, 18:05", starsze "03.11, 12:49". */
    fun past(at: LocalDateTime, today: LocalDate): String = when (at.toLocalDate()) {
        today -> at.format(TIME)
        today.minusDays(1) -> "wczoraj, " + at.format(TIME)
        else -> at.format(DAY_MONTH) + ", " + at.format(TIME)
    }

    /**
     * Dzień lekcji ("Następna lekcja · …"): "Dziś", "Jutro", w najbliższym tygodniu "Poniedziałek", dalej z datą
     * ("Poniedziałek 23.11") - po feriach sama nazwa dnia sugerowała najbliższy poniedziałek.
     */
    fun lessonDay(date: LocalDate, today: LocalDate): String = when {
        date == today -> "Dziś"
        date == today.plusDays(1) -> "Jutro"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, PL).replaceFirstChar { it.titlecase(PL) } +
            if (date.isAfter(today) && date.isBefore(today.plusDays(7))) "" else " " + date.format(DAY_MONTH)
    }

    /** Przyszłe chwile ("Najbliższe: …"): "dziś, 07:50", "jutro, 07:50", w tym tygodniu "czwartek, 07:50", dalej "12.11, 07:50". */
    fun upcoming(at: LocalDateTime, today: LocalDate): String {
        val date = at.toLocalDate()
        val day = when {
            date == today -> "dziś"
            date == today.plusDays(1) -> "jutro"
            date.isAfter(today) && date.isBefore(today.plusDays(7)) -> date.dayOfWeek.getDisplayName(TextStyle.FULL, PL)
            else -> date.format(DAY_MONTH)
        }
        return "$day, " + at.format(TIME)
    }
}
