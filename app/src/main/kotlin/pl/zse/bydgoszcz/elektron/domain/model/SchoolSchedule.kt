package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalTime

/**
 * Plan nauczyciela albo sali ze strony planu szkoły (plany/n*.html, plany/s*.html). Pobierany na żądanie,
 * nie trafia do bazy - to podgląd, a nie plan użytkownika.
 */
data class SchoolSchedule(
    val id: String,
    val kind: Kind,
    /** Tytuł ze strony: "M.Kowalski (Kw)", "104 niemiecki - Ab, Cd". */
    val title: String,
    /** "Obowiązuje od" ze strony (dd.MM.yyyy), jeśli jest. */
    val validFrom: String?,
    /** Godziny lekcji z tej strony: numer -> (od, do). */
    val bells: Map<Int, Pair<LocalTime, LocalTime>>,
    val lessons: List<ScheduleLesson>
) {
    enum class Kind { TEACHER, ROOM }

    /** Lekcje w dniu [day] (1 - poniedziałek .. 5 - piątek), po numerze. */
    fun day(day: Int): List<ScheduleLesson> = lessons.filter { it.day == day }.sortedBy { it.number }

    fun busy(day: Int, number: Int): Boolean = lessons.any { it.day == day && it.number == number }

    /**
     * Dzień jako kolejne wiersze: lekcje (kilka naraz - w jednym wierszu) i okienka między nimi ("2.-4." bez lekcji).
     * Przed pierwszą i po ostatniej lekcji okienek nie ma.
     */
    fun rows(day: Int): List<Row> {
        val byNumber = day(day).groupBy { it.number }
        if (byNumber.isEmpty()) return emptyList()
        val out = mutableListOf<Row>()
        var gapFrom: Int? = null
        for (n in byNumber.keys.min()..byNumber.keys.max()) {
            val here = byNumber[n]
            if (here == null) { if (gapFrom == null) gapFrom = n; continue }
            gapFrom?.let { out += Row.Gap(it, n - 1) }
            gapFrom = null
            out += Row.Lessons(n, here)
        }
        return out
    }

    sealed interface Row {
        data class Lessons(val number: Int, val lessons: List<ScheduleLesson>) : Row
        data class Gap(val from: Int, val to: Int) : Row
    }

    companion object {
        fun kindOf(id: String): Kind? = when (id.firstOrNull()) {
            'n' -> Kind.TEACHER
            's' -> Kind.ROOM
            else -> null
        }
    }
}

/** Jedna lekcja w planie nauczyciela / sali. */
data class ScheduleLesson(
    val day: Int,
    val number: Int,
    val subject: String?,
    /** Oddziały z grupą, np. "5D gr. 1", "1A". */
    val classes: List<String>,
    val teacher: String?,
    val teacherId: String?,
    val room: String?,
    val roomId: String?
)

/** Pozycja listy sal: numer (albo krótka nazwa) i reszta nazwy ze strony planu. */
object SchoolRoomNames {
    private val GUARDIANS = Regex("\\s+-\\s*(\\p{L}{1,3}(?:\\s*,\\s*\\p{L}{1,3})*)\\s*$")

    data class Parts(val label: String, val description: String?, val guardians: String?)

    /** "104 niemiecki - Ab, Cd" -> 104 / niemiecki / Ab, Cd; "Hala2 Hala Fit2" -> Hala2 / Hala Fit2. */
    fun parts(name: String): Parts {
        val trimmed = name.trim().replace(Regex("\\s+"), " ")
        val guardians = GUARDIANS.find(trimmed)
        val main = if (guardians != null) trimmed.substring(0, guardians.range.first).trim() else trimmed
        val label = main.substringBefore(' ')
        return Parts(label, main.substringAfter(' ', "").trim().ifEmpty { null }, guardians?.groupValues?.get(1)?.replace(Regex("\\s*,\\s*"), ", "))
    }
}
