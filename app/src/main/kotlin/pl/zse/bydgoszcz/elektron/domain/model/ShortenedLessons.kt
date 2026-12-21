package pl.zse.bydgoszcz.elektron.domain.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * Skrócone lekcje z informacji szkoły na stronie zastępstw. Godziny zmieniamy tylko wtedy, gdy treść jest
 * jednoznaczna; w pozostałych przypadkach dzień jest tylko oznaczony, a godziny zostają zwykłe.
 *
 *  - "według skróconego rozkładu", "lekcje skrócone", "lekcje skrócone do 30 minut" (bez innej długości i bez
 *    wskazania tylko części klas) -> rozkład zajęć skróconych szkoły ([SCHOOL_TIMES], obrazek
 *    plan_skrocone.jpg na stronie zastępstw: lekcje po 30 min od 7:05).
 *  - Godziny wypisane w treści ("1. 7:40-8:10", co najmniej 3 lekcje, rosnąco) -> te godziny.
 *  - Inna długość ("do 20 minut") albo tylko niektóre klasy -> oznaczenie bez zmiany godzin.
 *  - "zawieszone od 9h lekcyjnej", "odwołane od 7 lekcji", "zajęcia do 6 lekcji" -> lekcje od tego numeru
 *    się nie odbywają (tylko gdy nie chodzi o część klas).
 *  - Zaprzeczenie skrócenia nie wyklucza zawieszenia od wskazanego numeru lub godziny.
 */
object ShortenedLessons {

    /** Rozkład zajęć skróconych ZSE: numer lekcji -> (od, do). */
    val SCHOOL_TIMES: Map<Int, Pair<LocalTime, LocalTime>> = listOf(
        "7:05-7:35", "7:40-8:10", "8:15-8:45", "8:50-9:20", "9:30-10:00", "10:05-10:35", "10:40-11:10",
        "11:15-11:45", "11:50-12:20", "12:30-13:00", "13:05-13:35", "13:40-14:10", "14:15-14:45"
    ).mapIndexed { number, range ->
        val (from, to) = range.split('-').map { LocalTime.parse(it.padStart(5, '0')) }
        number to (from to to)
    }.toMap()

    /** Co wynika z informacji szkoły na dany dzień. [times] null - dzień tylko oznaczony (godziny niepewne). */
    data class Day(val times: Map<Int, Pair<LocalTime, LocalTime>>?, val suspendedFrom: Int?, val shortened: Boolean, val suspendedAt: LocalTime? = null) {
        fun activeBells(regular: Map<Int, Pair<LocalTime, LocalTime>>) =
            regular.filterNot { (number, range) -> isSuspended(number, range.first) }
                .mapValues { (number, range) -> times?.get(number) ?: range }

        fun summary() = listOfNotNull(
            when {
                !shortened -> null
                times == null -> "Skrócone lekcje, godziny niepotwierdzone"
                else -> "Skrócone lekcje"
            },
            suspendedAt?.let { "Zajęcia zawieszone od $it" }
                ?: suspendedFrom?.let { "Zajęcia zawieszone od $it. lekcji" }
        ).joinToString(" · ")

        fun isSuspended(number: Int, regularStart: LocalTime): Boolean =
            suspendedFrom?.let { number >= it } == true ||
                suspendedAt?.let { (times?.get(number)?.first ?: regularStart) >= it } == true
    }

    private val SHORT = Regex("skr[oó]c\\p{L}*\\s+(rozk[lł]ad|plan|lekcj|zaj[eę]ci)|(lekcj\\p{L}*|zaj[eę]ci\\p{L}*)\\s+(b[eę]d[aą]\\s+|zostan[aą]\\s+|s[aą]\\s+)?skr[oó]con")
    // "nie będą skrócone", "nie będzie skróconych lekcji", "nie będą jednak skrócone", "bez skracania", "odwołane skrócone".
    private val NEGATION = Regex("(nie\\s+(b[eę]d[aą]|b[eę]dzie|zostan[aą]|s[aą]|ma)\\s+(\\p{L}+\\s+){0,2}skr[oó]c|bez\\s+skr[oó]c|odwo[lł]an\\p{L}*\\s+skr[oó]con)")
    private val MINUTES = Regex("(\\d{2})\\s*(-\\s*)?(min\\b|minut)")
    // Część klas: "dla klas", "klasy 1", "1A", "I B" w tym samym zdaniu.
    private val PARTIAL = Regex("(?i:klas|grup|rocznik)|\\b[1-5]\\s?(?!h\\b)\\p{L}\\b|\\b(I{1,3}|IV|V)\\s?\\p{Lu}\\b")
    // Kropka po liczbie to numer lekcji ("od 9. lekcji"), ale nie godzina ("od 9.40", "do 10.35").
    private val NOT_SUSPENDED = Regex("nie\\s+(?:(?:s[aą]|b[eę]d[aą]|zostan[aą])\\s+)?(?:odwo[lł]an|zawieszon|zwolnien)")
    private val SUSPENDED = Regex("(zawieszon\\p{L}*|odwo[lł]an\\p{L}*|nie\\s+odb[eę]d[aą]\\s+si[eę]|zwolnien\\p{L}*)\\s+(\\p{L}+\\s+){0,2}od\\s+(\\d{1,2})\\s*(h|\\.(?!\\d)|-?ej|\\s*godz\\p{L}*\\s+lekcyjn|\\s*lekcji)")
    private val UNTIL = Regex("zaj[eę]cia\\s+(odb[eę]d[aą]\\s+si[eę]\\s+|trwaj[aą]\\s+|b[eę]d[aą]\\s+)?do\\s+(\\d{1,2})\\s*(h|\\.(?!\\d)|\\s*godz\\p{L}*\\s+lekcyjn|\\s*lekcji)")
    private val DISMISSED_AFTER = Regex("""\buczniowie\s+(?:(?:s[aą]|zostaj[aą]|zostan[aą]|b[eę]d[aą])\s+)?zwolnieni\s+(?:do\s+domu\s+)?po\s+(\d{1,2})\s+lekcji\b""")
    private val SUSPENDED_REVERSED = Regex("""\bod\s+(\d{1,2})\s*(?:h|-?ej)?\s*(?:godz\p{L}*\s+)?lekc\p{L}*\s+(?:zaj[eę]cia\s+)?(?:(?:zostaj[aą]|zostan[aą]|s[aą]|b[eę]d[aą])\s+)?(?:zawieszon|odwo[lł]an)""")
    private const val CLOCK = """(?:godz\p{L}*\s+)?(\d{1,2})[:.](\d{2})(?![\d.:]\d|\d)"""
    private const val CLASSES = """(?:zaj[eę]cia|lekcje)"""
    private const val CANCELLED = """(?:zawieszon|odwo[lł]an)\p{L}*"""
    private val CLASS_WORD = Regex("""\b$CLASSES\b""")
    private val SUSPENDED_AT = listOf(
        Regex("""\bod?\s+$CLOCK\s+$CLASSES\s+(?:(?:zostaj[aą]|zostan[aą]|s[aą]|b[eę]d[aą])\s+)?$CANCELLED"""),
        Regex("""$CANCELLED\s+(?:$CLASSES\s+)?od\s+$CLOCK"""),
        Regex("""$CLASSES\s+(?:odb[eę]d[aą]\s+si[eę]\s+|trwaj[aą]\s+|b[eę]d[aą]\s+)?(?:tylko\s+)?do\s+$CLOCK""")
    )
    // "Dla wszystkich klas", "cała szkoła" - wszyscy, a nie część klas.
    private val ALL_CLASSES = Regex("(?i)wszystk\\p{L}*\\s+(klas\\p{L}*|uczni\\p{L}*|oddzia[lł]\\p{L}*)|ca[lł]\\p{L}*\\s+szko[lł]\\p{L}*")
    private fun mentionsPart(text: String): Boolean = PARTIAL.containsMatchIn(text.replace(ALL_CLASSES, ""))
    private val TIME_LINE = Regex("(?m)^\\s*(\\d{1,2})\\s*(?:[.)]|\\s*lekcja|\\s*h)?\\s*[-–:]?\\s*(\\d{1,2})[:.](\\d{2})\\s*[-–]\\s*(\\d{1,2})[:.](\\d{2})")

    private val WEEKDAYS = listOf(
        java.time.DayOfWeek.MONDAY to Regex("poniedzia[lł]"), java.time.DayOfWeek.TUESDAY to Regex("\\bwtor"),
        java.time.DayOfWeek.WEDNESDAY to Regex("\\b[sś]rod"), java.time.DayOfWeek.THURSDAY to Regex("\\bczwart"),
        java.time.DayOfWeek.FRIDAY to Regex("\\bpi[aą]t")
    )
    private val DATE = Regex("\\b(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{4}))?\\b")

    /** Zdanie mówi o innym dniu niż [date] (dzień tygodnia albo data) - np. zapowiedź na piątek pod datą czwartku. */
    private fun aboutOtherDay(sentence: String, date: LocalDate?): Boolean {
        if (date == null) return false
        val l = sentence.lowercase()
        if (WEEKDAYS.any { (day, re) -> day != date.dayOfWeek && re.containsMatchIn(l) }) return true
        return DATE.findAll(l).any { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            // "12.20" to zwykle godzina - bez roku liczymy tylko zapisy, które godziną być nie mogą ("23.12").
            val isDate = mo in 1..12 && d in 1..31 && (m.groupValues[3].isNotEmpty() || !looksLikeTime(m.value))
            isDate && !(d == date.dayOfMonth && mo == date.monthValue)
        }
    }

    private fun looksLikeTime(value: String): Boolean {
        val (h, m) = value.split('.').map { it.toIntOrNull() ?: return false }
        return h in 6..20 && value.substringAfter('.').length == 2 && m in 0..59
    }

    /** [date] - dzień, pod którym jest informacja; zdania o innym dniu są pomijane. */
    fun detect(text: String?, date: LocalDate? = null): Day? {
        val raw = text?.takeIf { it.isNotBlank() } ?: return null
        val sentences = raw.replace(Regex("""(?i)\bgodz\.\s*(?=\d)"""), "godz ")
            .replace(Regex("""(?i)\b(\d{1,2})\.(?=\s+(?:lekcj|godz\p{L}*\s+lekcyjn|h\b))"""), "$1")
            .split(Regex("[.!?\\n]+(?=\\s|$)|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
            .filterNot { aboutOtherDay(it, date) }
        // Zaprzeczenie liczy się tylko w zdaniach o tym dniu: "W piątek lekcje nie będą skrócone" pod datą czwartku
        // nie kasuje skrócenia czwartku.
        val negated = sentences.any { NEGATION.containsMatchIn(it.lowercase()) }
        val shortSentences = if (negated) emptyList() else sentences.filter { SHORT.containsMatchIn(it.lowercase()) }
        val shortened = shortSentences.isNotEmpty()
        val partial = shortSentences.any { mentionsPart(it.replace(Regex("(?i)skr[oó]con\\p{L}*"), "")) }

        val suspended = sentences.firstNotNullOfOrNull { s ->
            val l = s.lowercase()
            if (NOT_SUSPENDED.containsMatchIn(l)) return@firstNotNullOfOrNull null
            if (mentionsPart(s.replace(Regex("(?i)(\\d{1,2})\\s*h\\b"), ""))) return@firstNotNullOfOrNull null
            SUSPENDED.find(l)?.groupValues?.get(3)?.toIntOrNull()
                ?: UNTIL.find(l)?.groupValues?.get(2)?.toIntOrNull()?.plus(1)
                ?: DISMISSED_AFTER.find(l)?.groupValues?.get(1)?.toIntOrNull()?.plus(1)
                ?: SUSPENDED_REVERSED.find(l)?.groupValues?.get(1)?.toIntOrNull()
        }?.takeIf { it in 0..12 }
        val suspendedAt = sentences.firstNotNullOfOrNull { s ->
            val l = s.lowercase()
            if (NOT_SUSPENDED.containsMatchIn(l) || mentionsPart(s) || !CLASS_WORD.containsMatchIn(l)) return@firstNotNullOfOrNull null
            SUSPENDED_AT.firstNotNullOfOrNull { it.find(l) }?.let { match ->
                val (hour, minute) = match.destructured
                if (hour.toInt() in 0..23 && minute.toInt() in 0..59) LocalTime.of(hour.toInt(), minute.toInt()) else null
            }
        }

        if (!shortened) return if (suspended == null && suspendedAt == null) null else Day(null, suspended, shortened = false, suspendedAt)

        val listed = listedTimes(raw)
        val minutes = shortSentences.flatMap { s -> MINUTES.findAll(s.lowercase()).mapNotNull { it.groupValues[1].toIntOrNull() } }.toSet()
        val times = when {
            partial -> null
            listed != null -> listed
            minutes.isEmpty() || minutes == setOf(30) -> SCHOOL_TIMES
            else -> null
        }
        return Day(times, suspended, shortened = true, suspendedAt)
    }

    /** Godziny wypisane w treści: co najmniej 3 lekcje, każda kończy się po początku, kolejne rosnąco. */
    private fun listedTimes(text: String): Map<Int, Pair<LocalTime, LocalTime>>? {
        val found = TIME_LINE.findAll(text).mapNotNull { m ->
            val (n, h1, m1, h2, m2) = m.destructured
            runCatching { n.toInt() to (LocalTime.of(h1.toInt(), m1.toInt()) to LocalTime.of(h2.toInt(), m2.toInt())) }.getOrNull()
        }.filter { (n, t) -> n in 0..12 && t.first < t.second }.toList()
        if (found.size < 3 || found.map { it.first }.toSet().size != found.size) return null
        val sorted = found.sortedBy { it.first }
        if (sorted.zipWithNext().any { (a, b) -> b.second.first < a.second.second }) return null
        return sorted.toMap()
    }

    /**
     * Lekcje z godzinami dnia skróconego i znacznikiem [Lesson.shortened]. Dni bez informacji - bez zmian.
     * Zawieszone lekcje dostają znacznik, a [SubstitutionDisplay.takesPlace] uznaje je za nieodbywające się.
     */
    fun apply(lessons: List<Lesson>, notices: Map<LocalDate, String>): List<Lesson> {
        if (notices.isEmpty()) return lessons
        val days = notices.mapNotNull { (date, text) -> detect(text, date)?.let { date to it } }.toMap()
        if (days.isEmpty()) return lessons
        return lessons.map { lesson ->
            val day = days[lesson.date] ?: return@map lesson
            val newTimes = day.times?.get(lesson.number)
            val suspended = day.isSuspended(lesson.number, lesson.timeFrom)
            if (!day.shortened && !suspended) return@map lesson
            lesson.copy(
                timeFrom = newTimes?.first ?: lesson.timeFrom,
                timeTo = newTimes?.second ?: lesson.timeTo,
                shortened = Lesson.Shortened(
                    regularFrom = lesson.timeFrom, regularTo = lesson.timeTo,
                    timesChanged = newTimes != null, uncertain = day.shortened && day.times == null, suspended = suspended
                )
            )
        }
    }

    /** Dopisek w wierszu planu (wyjaśnienie jest w nagłówku dnia): "skrócona · zwykle 08:55–09:40", "zawieszona". */
    fun rowLabel(s: Lesson.Shortened): String? = when {
        s.suspended -> "zawieszona"
        s.timesChanged -> "skrócona · zwykle ${s.regularFrom}–${s.regularTo}"
        else -> null
    }

    /** Nagłówek dnia w planie: tytuł i opis zmiany z informacji szkoły; null - zwykły dzień. */
    fun dayHeader(lessons: List<Lesson>): Pair<String, String>? {
        val changes = lessons.mapNotNull { it.shortened }
        if (changes.isEmpty()) return null
        val suspendedFrom = lessons.filter { it.shortened?.suspended == true }.minOfOrNull { it.number }
        val shortened = changes.any { it.timesChanged || it.uncertain }
        val title = if (shortened) "Skrócone lekcje" else "Zajęcia zawieszone"
        val text = buildList {
            when {
                changes.any { it.timesChanged } -> add("Godziny według rozkładu zajęć skróconych z informacji szkoły.")
                changes.any { it.uncertain } -> add("Informacja szkoły mówi o skróconych lekcjach, ale godzin nie da się pewnie ustalić - poniżej zwykłe godziny. Sprawdź informację szkoły.")
            }
            suspendedFrom?.let { add("Od $it. lekcji zajęcia zawieszone.") }
        }.joinToString(" ")
        return title to text
    }

    /** Krótki opis do planu: "Lekcja skrócona", "Zajęcia zawieszone", "Lekcje skrócone - godziny w informacji szkoły". */
    fun label(s: Lesson.Shortened): String = when {
        s.suspended -> "Zajęcia zawieszone (informacja szkoły)"
        s.timesChanged -> "Lekcja skrócona (informacja szkoły)"
        else -> "Lekcje skrócone - godziny w informacji szkoły"
    }
}
