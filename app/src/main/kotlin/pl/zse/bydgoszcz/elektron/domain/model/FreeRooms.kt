package pl.zse.bydgoszcz.elektron.domain.model

/**
 * Wolne sale według planów sal: sala bez lekcji w danym dniu tygodnia i numerze lekcji. Zastępstwo przeniesione
 * do sali (pole sali w zastępstwie, np. "218" albo "s. 218") zajmuje ją tego dnia; odwołanych lekcji nie liczymy
 * jako zwolnionych sal - zastępstwa nie mówią tego pewnie.
 */
object FreeRooms {

    data class Room(
        val id: String,
        val label: String,
        val description: String?,
        /** Ostatnia lekcja z rzędu, na której sala jest jeszcze wolna (np. wolna na 3., 4. i 5. -> 5). */
        val freeThrough: Int
    )

    data class Result(val free: List<Room>, val bySubstitution: List<String>, val missing: Int)

    /**
     * [rooms] - sale z listy szkoły (id "s12", pełna nazwa), [schedules] - wczytane plany sal po id, [day] 1-5,
     * [number] - numer lekcji, [lastNumber] - ostatnia lekcja dnia (do liczenia "wolna do"),
     * [substitutionRooms] - sale z zastępstw tego dnia na tej lekcji, [laterSubstitutionRooms] - na kolejnych lekcjach
     * (numer lekcji -> sale): zajęta tak sala kończy ciąg "wolna do".
     */
    fun compute(
        rooms: List<SchoolRoom>, schedules: Map<String, SchoolSchedule>, day: Int, number: Int, lastNumber: Int,
        substitutionRooms: Collection<String> = emptyList(), laterSubstitutionRooms: Map<Int, Collection<String>> = emptyMap()
    ): Result {
        val taken = substitutionRooms.mapNotNull(::roomKey).toSet()
        val takenLater = laterSubstitutionRooms.mapValues { (_, list) -> list.mapNotNull(::roomKey).toSet() }
        val bySubstitution = mutableListOf<String>()
        val free = rooms.filterNot { REMOTE.containsMatchIn(it.name) }.mapNotNull { room ->
            val schedule = schedules[room.id] ?: return@mapNotNull null
            if (schedule.busy(day, number)) return@mapNotNull null
            val parts = SchoolRoomNames.parts(room.name)
            if (roomKey(parts.label) in taken) { bySubstitution += parts.label; return@mapNotNull null }
            var through = number
            val key = roomKey(parts.label)
            while (through < lastNumber && !schedule.busy(day, through + 1) && key !in takenLater[through + 1].orEmpty()) through++
            Room(room.id, parts.label, parts.description, through)
        }.sortedWith(ORDER)
        return Result(free, bySubstitution.sortedWith(LABEL_ORDER), rooms.count { it.id !in schedules })
    }

    /** "s. 218", "218", "S.218" -> "218"; opis bez numeru ("Zajęcia Świetlicowe") -> null. */
    internal fun roomKey(text: String?): String? {
        val t = text?.trim()?.lowercase()?.removePrefix("s.")?.removePrefix("sala")?.trim() ?: return null
        return t.takeIf { it.isNotEmpty() && it.any(Char::isDigit) && ' ' !in it }
    }

    /** "4 Zdalne, Indywidualne" - nauczanie zdalne, a nie sala do zajęcia. */
    private val REMOTE = Regex("(?i)zdaln")

    private val LABEL_ORDER = compareBy<String>({ it.toIntOrNull() == null }, { it.toIntOrNull() ?: 0 }, { it.lowercase() })
    private val ORDER = compareBy<Room, String>(LABEL_ORDER) { it.label }
}
