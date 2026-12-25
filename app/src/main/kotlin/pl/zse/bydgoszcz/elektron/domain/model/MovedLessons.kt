package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * Lekcja przeniesiona na inną godzinę albo inny dzień. Strona zastępstw podaje tylko jeden z dwóch terminów:
 *  - stary: "przeniesiona na 22.10.2026 (0)", uwagi "Zajęcia przeniesione na 0 h lek. do sali 215". Dawniej lekcja znikała
 *    z planu: aplikacja zapowiadała początek o 8:55, choć klasa zaczynała o 7:05, a przy zamianie dwóch lekcji miejscami
 *    nie odbywała się żadna z nich. Trafia w nowe miejsce, gdy klasa nie ma tam innej lekcji (albo ta też się nie odbywa),
 *    uwagi nie podają innego numeru niż wpis, a godzina dzwonka jest znana ([place]);
 *  - nowy: zastępca prowadzi swoją lekcję z innej godziny - "za ostatnią lekcję", "przeniesione z 1h lek.". Dawniej ta lekcja
 *    zostawała też w swojej godzinie: przypomnienie o 1. lekcji, której nie ma, i koniec dnia o godzinę za późno. Teraz się
 *    tam nie odbywa, o ile zastępca naprawdę uczy wtedy tę klasę ([withoutSources]).
 *
 * Gdy coś się nie zgadza, zostaje sama informacja szkoły, jak dotąd.
 */
object MovedLessons {

    private data class Slot(val date: LocalDate, val number: Int)
    private class Move(val lesson: Lesson, val sub: Substitution, val slot: Slot)

    private val TARGET = Regex("""^\s*przeniesion\p{L}*\s+na\s+(\d{1,2})\.(\d{1,2})\.(\d{4})\s*\((\d{1,2})\)""", RegexOption.IGNORE_CASE)
    /** "Na 0 h lek.", "na piątek na 7 h lekcyjną", "na 7. godzinę". */
    private val HOUR = Regex("""(?<!\p{L})na\s+(\d{1,2})\.?\s*(?:h(?!\p{L})|godz|lek)""", RegexOption.IGNORE_CASE)
    /** "Do sali 215", "sala pc2"; "do sali gimnastycznej" zostaje w uwagach. */
    private val ROOM = Regex("""(?<!\p{L})sal[aięy]\s+(?:nr\s+)?(\p{L}{0,3}-?\d[\p{L}\d]{0,4})""", RegexOption.IGNORE_CASE)

    /** "Za ostatnią lekcję", "z 1h lek.", "przeniesione z lekcji 1.", "za 0.lek.", "z I godz. lekcyjnej"; samo "z 1H" to klasa. */
    private val SOURCE = Regex(
        """(?<!\p{L})(?:za|ze?)\s+(?:(osta+tni|pierwsz)\p{L}*\s+(?:lekcj|godz)|lekcji\s+(\d{1,2})|(\d{1,2}|[IVX]{1,4})\.?\s*(?:h\.?\s*)?(?:godz|lek))""",
        RegexOption.IGNORE_CASE
    )
    private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")
    private const val FIRST = -1
    private const val LAST = -2
    /** "Przeniesiona z czwartku z 0 godz. lekcyjnej", "z 20 grudnia": nie wiadomo, czy chodzi o miniony, czy o następny tydzień. */
    private val OTHER_DAY = Regex(
        """poniedzia|wtor|[śs]rod|czwart|pi[ąa]t|sobot|\d\.(?:0[1-9]|1[0-2])(?!\d)|stycznia|lutego|marca|kwietnia|""" +
            """(?<!\p{L})maja(?!\p{L})|czerwca|lipca|sierpnia|wrze[śs]nia|pa[źz]dziernika|listopada|grudnia""", RegexOption.IGNORE_CASE
    )
    private val WHOLE_CLASS = Regex("(?:klasa|oddzia[lł]) przychodzi|ca[lł]a klasa", RegexOption.IGNORE_CASE)
    private val PART_OF_CLASS = Regex("""grup|(?<!\p{L})gr\.|osob""", RegexOption.IGNORE_CASE)

    /** Dzwonki szkoły w zwykły dzień - gdy klasa nie ma w planie żadnej lekcji o tym numerze (zwykle 0). */
    private val BELLS: Map<Int, Pair<LocalTime, LocalTime>> = listOf(
        "07:05-07:50", "08:00-08:45", "08:55-09:40", "09:50-10:35", "10:45-11:30", "11:40-12:25", "12:45-13:30",
        "13:40-14:25", "14:45-15:30", "15:40-16:25", "16:35-17:20", "17:25-18:10", "18:15-19:00"
    ).mapIndexed { number, range -> number to range.split('-').map(LocalTime::parse).let { (from, to) -> from to to } }.toMap()

    /** Nowy dzień lekcji z wpisu "przeniesiona na 22.10.2026 (0)"; null - inny wpis albo nie wiadomo, o którą godzinę chodzi. */
    fun targetDate(sub: Substitution): LocalDate? = slot(sub)?.date

    private fun slot(sub: Substitution): Slot? {
        val (day, month, year, number) = TARGET.find(sub.roomOrInfo)?.destructured ?: return null
        val hours = HOUR.findAll(sub.notes.orEmpty()).map { it.groupValues[1].toInt() }.toList()
        // Wpis "(7)", a w uwagach "na 6 h lek." - szkoła sama się nie zgadza, więc nie zgadujemy.
        if (!SubstitutionDisplay.freesLesson(sub) || hours.isNotEmpty() && number.toInt() !in hours) return null
        return runCatching { Slot(LocalDate.of(year.toInt(), month.toInt(), day.toInt()), number.toInt()) }.getOrNull()
    }

    /**
     * [plan] - lekcje z zastępstwami w dniach [days], [outside] - lekcje spoza tych dni, które się na nie przenoszą
     * ([targetDate]), [substitutions] - wszystkie wpisy (także przy pustych miejscach planu).
     */
    fun apply(plan: List<Lesson>, outside: List<Lesson>, substitutions: List<Substitution>, days: ClosedRange<LocalDate>): List<Lesson> {
        val lessons = withoutSources(plan)
        val all = lessons + outside
        val moves = all.flatMap { lesson -> lesson.substitutions.mapNotNull { sub -> slot(sub)?.takeIf { it.date in days }?.let { Move(lesson, sub, it) } } }
        if (moves.isEmpty()) return lessons
        val planned = lessons.associateBy(::key)
        val placed = moves.groupBy { it.lesson.classId to it.slot }
            .mapNotNull { (key, group) -> place(key.second, group, planned[key], all, substitutions) }.associateBy(::key)
        return (lessons.filterNot { key(it) in placed } + placed.values).sortedWith(compareBy({ it.date }, { it.classId }, { it.number }))
    }

    private fun key(lesson: Lesson) = lesson.classId to Slot(lesson.date, lesson.number)

    private fun place(slot: Slot, moves: List<Move>, planned: Lesson?, all: List<Lesson>, substitutions: List<Substitution>): Lesson? {
        if (planned != null && !SubstitutionDisplay.cancelled(planned)) return null
        val day = DayOfWeek.fromIso(slot.date.dayOfWeek.value)?.takeIf { it <= DayOfWeek.PIATEK } ?: return null
        val (from, to) = planned?.let { it.timeFrom to it.timeTo } ?: bell(slot.number, all) ?: return null
        val source = moves.first().lesson
        val groups = moves.flatMap(::groups).distinct().ifEmpty { return null }
        // Wpis przy zajętym miejscu mówi o lekcji, która stąd zniknęła, a przy pustym - o tej przeniesionej.
        val own = if (planned != null) emptyList() else substitutions.filter {
            it.date == slot.date && it.lessonNumber == slot.number &&
                it.classShortName.equals(ClassNames.shortName(source.className), ignoreCase = true)
        }
        // Własny identyfikator: lekcja ukryta w planie ucznia, która była w tym miejscu, nie może ukryć przeniesionej.
        return Lesson("${source.id}>${slot.date.toEpochDay()}|${slot.number}", source.classId, source.className, slot.date, day, slot.number,
            from, to, groups, note = moves.map { label(it.lesson, slot) }.distinct().joinToString(" · "),
            substitution = LessonGroups.pickSubstitution(own, groups), substitutions = own, moved = Lesson.Moved(planned))
    }

    /** Grupy, których dotyczy wpis, z salą z uwag (bez niej - z planu). */
    private fun groups(move: Move): List<LessonGroup> {
        val room = ROOM.find(move.sub.notes.orEmpty())?.groupValues?.get(1)
        return move.lesson.groups.filter { LessonGroups.substitutionMatchesGroups(move.sub, listOf(it)) }
            .map { if (room == null) it else it.copy(room = room, roomUrl = null) }
    }

    private fun bell(number: Int, known: List<Lesson>): Pair<LocalTime, LocalTime>? =
        known.firstOrNull { it.number == number }?.let { it.timeFrom to it.timeTo }
            // Stały rozkład tylko wtedy, gdy zgadza się ze wszystkimi lekcjami klasy (szkoła mogła zmienić dzwonki).
            ?: BELLS[number]?.takeIf { known.all { l -> BELLS[l.number] == l.timeFrom to l.timeTo } }

    private fun label(from: Lesson, slot: Slot): String =
        if (from.date == slot.date) "Przeniesiona z ${from.number}. lekcji"
        else "Przeniesiona z ${from.date.format(DateTexts.DAY_MONTH)}, ${from.number}. lekcja"

    /** Numer lekcji, którą zastępca prowadzi tutaj zamiast o jej godzinie, albo [FIRST] i [LAST]; null - uwagi o tym nie mówią. */
    private fun source(sub: Substitution): Int? {
        val note = sub.notes ?: return null
        val (position, after, before) = SOURCE.find(note)?.destructured ?: return null
        if (OTHER_DAY.containsMatchIn(note)) return null
        if (position.isNotEmpty()) return if (position.startsWith("o", ignoreCase = true)) LAST else FIRST
        val number = after + before
        return number.toIntOrNull() ?: (ROMAN.indexOf(number.uppercase()) + 1).takeIf { it > 0 }
    }

    private fun withoutSources(lessons: List<Lesson>): List<Lesson> {
        val days = lessons.filter { lesson -> lesson.substitutions.any { source(it) != null } }.mapTo(HashSet()) { it.classId to it.date }
        if (days.isEmpty()) return lessons
        val changed = lessons.groupBy { it.classId to it.date }.filterKeys { it in days }.values.flatMap(::dayWithoutSources).associateBy(::key)
        return lessons.map { changed[key(it)] ?: it }
    }

    private fun dayWithoutSources(lessons: List<Lesson>): List<Lesson> {
        val day = lessons.sortedBy { it.number }.toMutableList()
        val waiting = day.flatMap { at -> at.substitutions.filter { !it.substituteTeacher.isNullOrBlank() && source(it) != null }.map { at to it } }.toMutableList()
        val left = HashSet<Int>()
        fun leave(at: Lesson, sub: Substitution): Boolean {
            val index = index(day, sub, left)
            day[index] = day.getOrNull(index)?.let { without(it, at, sub) } ?: return false
            left += index
            return true
        }
        // Do skutku: przy dwóch wpisach "za ostatnią lekcję" drugi mówi o lekcji przed tą, która już się nie odbywa.
        do { val done = waiting.firstOrNull { (at, sub) -> leave(at, sub) } } while (done != null && waiting.remove(done))
        return day
    }

    /** Miejsce lekcji z uwag [sub] w planie dnia; [left] - lekcje już przeniesione według innych wpisów. */
    private fun index(day: List<Lesson>, sub: Substitution, left: Set<Int>): Int {
        val number = source(sub)
        if (number != FIRST && number != LAST) return day.indexOfFirst { it.number == number }
        // Ostatnia lekcja tej grupy. Gdy szkoła sama odwołała lekcję zastępcy, uwagi mówią o niej, a nie o wcześniejszej.
        val own = day.indices.filter { i ->
            LessonGroups.substitutionMatchesGroups(sub, day[i].groups) &&
                (!SubstitutionDisplay.cancelled(day[i]) || i !in left && day[i].groups.any { teaches(sub, it) })
        }
        return (if (number == LAST) own.lastOrNull() else own.firstOrNull()) ?: -1
    }

    private fun teaches(sub: Substitution, group: LessonGroup) = PossibleSubstitutions.sameTeacher(sub.substituteTeacher.orEmpty(), group.teacherFullName)

    /**
     * [lesson] bez zajęć, które zastępca z wpisu [sub] prowadzi na lekcji [at]. Null - nie uczy wtedy tej klasy, szkoła podała
     * dla tych zajęć co innego albo nie da się wskazać samych jego grup.
     */
    private fun without(lesson: Lesson, at: Lesson, sub: Substitution): Lesson? {
        val (own, others) = lesson.groups.partition { teaches(sub, it) }
        if (own.isEmpty() || lesson.number == at.number || lesson.substitutions.any { LessonGroups.substitutionMatchesGroups(it, own) }) return null
        val labels = own.map { LessonGroups.parse(it.subject)?.label }
        // Wpis o jednej grupie nie odwołuje wspólnej lekcji całej klasy.
        if (null in labels && !wholeClass(at, sub)) return null
        val numbers = if (others.isEmpty()) listOf(null) else labels.map { it?.let(LessonGroups::labelNumber) ?: return null }.distinct()
        val moved = numbers.map {
            Substitution("${sub.id}>${lesson.number}|${it ?: 0}", lesson.date, lesson.number, sub.classShortName, it,
                roomOrInfo = "Przeniesiona na ${at.number}. lekcję", substituteTeacher = null, notes = null, originalTeacher = sub.substituteTeacher.orEmpty())
        }
        // Ten sam numer w innym podziale ("2/2" obok "2/3") zwolniłby także cudzą grupę.
        if (others.any { group -> moved.any { LessonGroups.substitutionMatchesGroups(it, listOf(group)) } }) return null
        val all = lesson.substitutions + moved
        return lesson.copy(substitution = LessonGroups.pickSubstitution(all, lesson.groups), substitutions = all)
    }

    /** Zmiana dotyczy całej klasy: tak mówią uwagi albo obie grupy mają ten sam dopisek ("przeniesione z 0h lek."). */
    private fun wholeClass(at: Lesson, sub: Substitution): Boolean {
        val note = sub.notes.orEmpty()
        if (WHOLE_CLASS.containsMatchIn(note)) return true
        if (PART_OF_CLASS.containsMatchIn(note)) return false
        if (sub.groupNumber == null) return true
        val same = at.substitutions.filter { source(it) == source(sub) }
        return same.distinctBy { it.groupNumber }.size > 1 && at.groups.all { group -> same.any { LessonGroups.substitutionMatchesGroups(it, listOf(group)) } }
    }

    /** Plan ze strony szkoły, bez przeniesionych lekcji - np. do eksportu "bez zastępstw". */
    fun undo(lessons: List<Lesson>): List<Lesson> = lessons.mapNotNull { lesson ->
        val moved = lesson.moved ?: return@mapNotNull lesson
        moved.replaced?.copy(personalDayOff = lesson.personalDayOff, hidden = lesson.hidden)
    }
}
