package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * Pojedyncza lekcja w planie. Substitution jest null w normalnym planie,
 * wypełniane przez use case, gdy dla (date, number, classId) istnieje zastępstwo.
 *
 * [substitutions] - WSZYSTKIE zastępstwa tej lekcji (np. osobne dla grupy 1 i grupy 2);
 * [substitution] to wybrane dla widocznych grup (LessonGroups.pickSubstitution).
 */
data class Lesson(
    val id: String,
    val classId: String,
    val className: String,
    val date: LocalDate,
    val dayOfWeek: DayOfWeek,
    val number: Int,
    val timeFrom: LocalTime,
    val timeTo: LocalTime,
    val groups: List<LessonGroup>,
    val note: String?,
    val substitution: Substitution?,
    val substitutions: List<Substitution> = listOfNotNull(substitution),
    /**
     * Zastępstwa bez przypisanej klasy, które pasują do tej lekcji dniem, numerem i nauczycielem ([PossibleSubstitutions]) -
     * pokazywane jako "Możliwe zastępstwo", nie jako pewne zastępstwo (bez powiadomień, widżetów i zmiany karty).
     */
    val possibleSubstitutions: List<Substitution> = emptyList(),
    /** Zmiana z informacji szkoły (skrócone lekcje, zawieszone zajęcia) - [ShortenedLessons]; null - zwykły dzień. */
    val shortened: Shortened? = null,
    val personalDayOff: Boolean = false,
    /** Ukryty tylko ten termin w planie ucznia. Niezależnie od ukrycia całego dnia. */
    val hidden: Boolean = false,
    /** Lekcja przeniesiona tu z innego terminu ([MovedLessons]), [note] mówi skąd; null - lekcja z planu. */
    val moved: Moved? = null
) {
    /** [replaced] - lekcja z planu, która była w tym miejscu i się nie odbywa (np. zamiana dwóch lekcji); null - miejsce było puste. */
    data class Moved(val replaced: Lesson?)

    /**
     * [regularFrom]/[regularTo] - godziny z planu (lekcja ma już godziny dnia skróconego), [timesChanged] - godziny
     * zmienione, [uncertain] - skrócone, ale godzin nie dało się pewnie ustalić, [suspended] - zajęcia zawieszone.
     */
    data class Shortened(
        val regularFrom: LocalTime,
        val regularTo: LocalTime,
        val timesChanged: Boolean,
        val uncertain: Boolean,
        val suspended: Boolean
    )

    /** Lekcja z godzinami z planu (bez zmian z informacji szkoły) - np. do eksportu planu. */
    fun regular(): Lesson = shortened?.let { copy(timeFrom = it.regularFrom, timeTo = it.regularTo, shortened = null) } ?: this
}
