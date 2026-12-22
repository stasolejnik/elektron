package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Jedno miejsce z logiką "czy to zastępstwo dotyczy tej klasy" — wcześniej ta sama
 * logika (i te same bugi: brak ignoreCase) była skopiowana w SyncWorker,
 * SubstitutionsViewModel, DashboardViewModel i odbiorniku FCM. Teraz wszystkie
 * cztery miejsca wołają to samo.
 */
object SubstitutionRelevance {
    fun matchesClass(sub: Substitution, classShortName: String): Boolean =
        sub.classShortName.equals(classShortName, ignoreCase = true)

    /**
     * Czy dzisiejsze lekcje klasy już się skończyły (po filtrze grup). Liczony jest koniec
     * ostatniej lekcji W PLANIE - także zwolnionej, żeby informacja "Uczniowie zwolnieni do
     * domu" była widoczna w zakładce Zastępstwa przez cały dzień lekcji. Bez planu na dziś:
     * false (nic nie chowamy na ślepo).
     */
    fun todayFinished(todayLessons: List<Lesson>, now: LocalTime): Boolean {
        val end = todayLessons.maxOfOrNull { it.timeTo } ?: return false
        return now >= end
    }

    /**
     * Koniec każdej lekcji wg dzwonków (numer -> godzina). Z planu klasy - dzwonki są wspólne,
     * więc liczą się też lekcje innych grup i innych dni (zastępstwo za lekcję, której
     * użytkownik nie ma po filtrze grup, też ma koniec).
     */
    fun lessonEnds(
        lessons: List<Lesson>,
        today: LocalDate = LocalDate.now(CalendarExport.SCHOOL_ZONE)
    ): Map<Int, LocalTime> =
        lessons.groupBy { it.number }.mapValues { (_, sameNumber) ->
            // Inne dni są tylko rezerwą, gdy dziś tego numeru nie ma w planie.
            sameNumber.filter { it.date == today }.maxOfOrNull { it.timeTo } ?: sameNumber.maxOf { it.timeTo }
        }

    /**
     * Wpisy bez klasy do części "Bez przypisanej klasy" ([all] - zastępstwa wszystkich klas). Gdy szkoła wymieniła
     * w uwagach klasy ("5D-j2,5I-j2"), wpis ma kopie z tymi klasami i dotyczy ich - u innych klas pojawia się tylko
     * jako "Możliwe zastępstwo" ([possible]: ID wpisów, których nauczyciel uczy ucznia na tej lekcji). Dawniej
     * zostawał u wszystkich, choć uwagi mówiły, kogo dotyczy. Klasa z własną kopią z uwag ([own]) nie widzi go drugi raz.
     */
    fun unassignedShown(all: List<Substitution>, own: List<Substitution>, possible: Set<String>): List<Substitution> {
        fun lesson(s: Substitution) = Triple(s.date, s.lessonNumber, s.originalTeacher)
        val ownCopies = own.filter { it.fromNotes }.mapTo(HashSet(), ::lesson)
        val namedInNotes = all.filter { it.fromNotes }.mapTo(HashSet(), ::lesson)
        return all.filter { it.classShortName.isBlank() && lesson(it) !in ownCopies }
            .filter { lesson(it) !in namedInNotes || it.id in possible }
    }

    /**
     * Zastępstwo już minęło (jego lekcja się skończyła) - znika z zakładki Zastępstwa i ze
     * strony głównej; w planie lekcji zostaje. Nieznany koniec lekcji: do końca dnia.
     */
    fun isOver(sub: Substitution, now: LocalDateTime, ends: Map<Int, LocalTime>): Boolean {
        val today = now.toLocalDate()
        return when {
            sub.date < today -> true
            sub.date > today -> false
            else -> ends[sub.lessonNumber]?.let { now.toLocalTime() >= it } ?: false
        }
    }
}
