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

    /** Kopia tylko dla wybranej daty. Oryginalny rozkład pozostaje dla pozostałych dni. */
    fun forDay(change: ShortenedLessons.Day?): SchoolSchedule {
        if (change == null) return this
        val active = change.activeBells(bells)
        return copy(bells = active, lessons = lessons.filter { it.number in active })
    }

    fun busy(day: Int, number: Int): Boolean = lessons.any { it.day == day && it.number == number }

    /**
     * Dzień jako kolejne wiersze: lekcje (kilka naraz - w jednym wierszu) i okienka między nimi ("2.-4." bez lekcji).
     * Przed pierwszą i po ostatniej lekcji okienek nie ma.
     */
    fun rows(day: Int, movedIn: Set<Int> = emptySet()): List<Row> {
        val byNumber = day(day).groupBy { it.number }
        // [movedIn] - lekcje, na które zastępstwo przenosi zajęcia do tej sali (tylko tam, gdzie planu nie ma).
        val moved = movedIn - byNumber.keys
        val used = byNumber.keys + moved
        if (used.isEmpty()) return emptyList()
        val out = mutableListOf<Row>()
        var gapFrom: Int? = null
        for (n in used.min()..used.max()) {
            val here = byNumber[n]
            if (here == null && n !in moved) { if (gapFrom == null) gapFrom = n; continue }
            gapFrom?.let { out += Row.Gap(it, n - 1) }
            gapFrom = null
            out += if (here != null) Row.Lessons(n, here) else Row.Moved(n)
        }
        return out
    }

    sealed interface Row {
        data class Lessons(val number: Int, val lessons: List<ScheduleLesson>) : Row
        data class Gap(val from: Int, val to: Int) : Row
        /** Bez lekcji w planie sali, ale zastępstwo przenosi tu zajęcia. */
        data class Moved(val number: Int) : Row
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

/**
 * Zastępstwa dotyczące lekcji z planu nauczyciela / sali: ten sam numer lekcji i oddział z planu ("3D gr. 2" -> 3D).
 * Zastępstwo dla innej grupy oddziału jest pomijane; dla całego oddziału (bez grupy) - zawsze pasuje.
 * [subs] - zastępstwa z dnia lekcji (wszystkich klas).
 */
object ScheduleSubstitutions {
    private val GROUP = Regex("gr\\.\\s*(\\d+)")

    /** Zastępstwa przenoszące zajęcia do sali [roomLabel] ("204", "s. 204") - jak przy wolnych salach. */
    fun movedTo(roomLabel: String?, subs: List<Substitution>): List<Substitution> {
        val key = FreeRooms.roomKey(roomLabel) ?: return emptyList()
        return subs.filter { FreeRooms.roomKey(it.roomOrInfo) == key }
    }

    fun forLesson(lesson: ScheduleLesson, subs: List<Substitution>): List<Substitution> {
        val classes = lesson.classes.map { label ->
            label.substringBefore(' ').uppercase() to GROUP.find(label)?.groupValues?.get(1)?.toIntOrNull()
        }
        if (classes.isEmpty()) return emptyList()
        return subs.filter { sub ->
            sub.lessonNumber == lesson.number && sub.classShortName.isNotBlank() && classes.any { (short, group) ->
                sub.classShortName.equals(short, ignoreCase = true) &&
                    (sub.groupNumber == null || group == null || sub.groupNumber == group)
            }
        }.distinctBy { it.id }
    }
}

/** Pozycja listy sal: numer (albo krótka nazwa) i reszta nazwy ze strony planu. */
object SchoolRoomNames {
    /** Szkoła bywa niedokładna: "306 chemia - Ry,", "pc5 prac. komp.- Kt, Pt", "W-5 warsztat W-5, - Kj, Sm". */
    private val GUARDIANS = Regex(",?(?:\\s+|(?<=\\.))-\\s*(\\p{L}{1,3}(?:\\s*,\\s*\\p{L}{1,3})*)\\s*,?\\s*$")
    private val SPACES = Regex("\\s+")
    private val COMMA = Regex("\\s*,\\s*")

    data class Parts(val label: String, val description: String?, val guardians: String?)

    /** "104 niemiecki - Ab, Cd" -> 104 / niemiecki / Ab, Cd; "Hala2 Hala Fit2" -> Hala2 / Hala Fit2. */
    fun parts(name: String): Parts {
        val trimmed = name.trim().replace(SPACES, " ")
        val guardians = GUARDIANS.find(trimmed)
        val main = if (guardians != null) trimmed.substring(0, guardians.range.first).trim() else trimmed
        val label = main.substringBefore(' ')
        return Parts(label, main.substringAfter(' ', "").trim().ifEmpty { null }, guardians?.groupValues?.get(1)?.replace(COMMA, ", "))
    }
}
