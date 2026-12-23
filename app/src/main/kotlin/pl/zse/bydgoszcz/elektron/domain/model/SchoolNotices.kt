package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Informacja szkoły pod datą na stronie zastępstw: [text] (podział na linie zachowany, bez linii
 * publikacji), [images] - obrazki z serwerów szkoły (np. skrócony plan zajęć), [updated] - ostatnia
 * linia "Publikacja / Aktualizacja: …" (pokazywana małym podpisem, nie jako treść).
 */
data class SchoolNotice(val text: String, val images: List<String> = emptyList(), val updated: String? = null) {
    /** Jest co pokazać na karcie (treść albo obrazek); sama godzina aktualizacji - nie. */
    val hasContent: Boolean get() = text.isNotBlank() || images.isNotEmpty()

    /** Treść do pokazania: strzałki pisane na stronie szkoły znakami ("pc2 <-> pc5") jako "↔", "→", "←". */
    val displayText: String get() = text.replace("<->", "↔").replace("<=>", "⇔").replace("->", "→").replace("<-", "←")
}

/** Informacje szkoły ze strony zastępstw (np. o oddawaniu krwi) - który dzień pokazać na stronie głównej. */
object SchoolNotices {
    /**
     * Informacja dla ucznia klasy [classShortName]: linia, która wymienia klasy ("Klasa 4d na wycieczce - … z klasą
     * 4e", "Klasa 5H+5J …"), zostaje tylko dla tych klas; linia bez klasy - dla wszystkich. Szkoła pisze każdą sprawę
     * w osobnej linii. Sam nagłówek ("UWAGA:"), który został po usunięciu spraw innych klas, znika razem z nimi. [mentioned] - klasy wymienione w linii (z listy klas szkoły). Bez wybranej klasy - całość.
     */
    fun forClass(notice: SchoolNotice, classShortName: String?, mentioned: (String) -> List<String>): SchoolNotice {
        if (classShortName.isNullOrBlank() || notice.text.isBlank()) return notice
        val lines = notice.text.lines()
        val kept = lines.filter { line ->
            val classes = mentioned(line)
            classes.isEmpty() || classes.any { it.equals(classShortName, ignoreCase = true) }
        }
        val onlyHeading = kept.size < lines.size && kept.all { it.isBlank() || HEADING.matches(it) }
        return notice.copy(text = if (onlyHeading) "" else kept.joinToString("\n").trim())
    }

    /**
     * Powiadomienia: nowa albo zmieniona treść informacji na dziś i kolejne dni (sama godzina
     * aktualizacji ani same obrazki - nie). Najwyżej 3, od najbliższego dnia.
     */
    fun toNotify(before: Map<LocalDate, SchoolNotice>, after: Map<LocalDate, SchoolNotice>, today: LocalDate): List<Pair<LocalDate, SchoolNotice>> =
        after.filter { (day, notice) ->
            val text = comparable(notice.text)
            !day.isBefore(today) && text.isNotEmpty() && before[day]?.text?.let(::comparable) != text
        }
            .toList().sortedBy { it.first }.take(3)

    /**
     * Tekst do porównania: same litery i cyfry, bez różnic w wielkości liter, odstępach, podziale linii i znakach. Szkoła poprawia czasem sam zapis
     * ("Uwaga:" w osobnej linii, potem "UWAGA: …" w jednej, samotny ">" na końcu) - dawniej każda taka poprawka dawała kolejne powiadomienie
     * "Informacja szkoły" z tą samą treścią.
     */
    internal fun comparable(text: String): String = text.lowercase().replace(NOT_TEXT, " ").trim()

    private val HEADING = Regex("(?i).*:\\s*|\\P{L}*uwaga\\P{L}*")

    private val NOT_TEXT = Regex("[^\\p{L}\\d]+")

    /**
     * Informacja dla dnia, który pokazuje strona główna: dziś, a po dzisiejszych lekcjach następny dzień
     * z lekcjami ([nextLessonDate], inaczej jutro). Dzień bez lekcji (weekend, dzień wolny): najpierw
     * dzisiejsza informacja, potem tego następnego dnia. [lessons] po filtrze grup; zwolnione się nie liczą.
     */
    fun forDashboard(
        notices: Map<LocalDate, SchoolNotice>,
        lessons: List<Lesson>,
        now: LocalDateTime,
        nextLessonDate: LocalDate?
    ): Pair<LocalDate, SchoolNotice>? {
        val today = now.toLocalDate()
        val held = lessons.filter { it.date == today && SubstitutionDisplay.takesPlace(it) }
        val next = nextLessonDate?.takeIf { it > today } ?: today.plusDays(1)
        val days = when {
            held.any { it.timeTo > now.toLocalTime() } -> listOf(today)
            held.isNotEmpty() -> listOf(next)
            else -> listOf(today, next)
        }
        return days.firstNotNullOfOrNull { d -> notices[d]?.takeIf { it.hasContent }?.let { d to it } }
    }
}
