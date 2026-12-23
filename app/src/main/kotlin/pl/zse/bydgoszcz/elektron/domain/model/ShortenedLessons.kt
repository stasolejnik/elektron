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
 *    się nie odbywają (tylko gdy zdanie mówi o całej szkole - [concernsEveryone]).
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
    // "nie będą skrócone", "nie będzie skróconych lekcji", "nie będą jednak skrócone", "bez skracania", "odwołane skrócone",
    // "odwołujemy skrócone lekcje", "rezygnujemy ze skróconych lekcji", "lekcje skrócone odwołane", "skrócony plan zajęć dziś nie obowiązuje".
    private val NEGATION = Regex("""nie\s+(?:b[eę]d[aą]|b[eę]dzie|zostan[aą]|s[aą]|ma)\s+(?:\p{L}+\s+){0,2}skr[oó]c|bez\s+skr[oó]c|odwo[lł]an\p{L}*\s+skr[oó]con|""" +
        """(?<!nie\s)\b(?:odwo[lł]uj|rezygnuj)\p{L}*\s+(?:\p{L}+\s+){0,2}skr[oó]c|""" +
        """skr[oó]c\p{L}*\s+(?:(?:lekcj|zaj[eę][cć]|plan|rozk[lł]ad)\p{L}*\s+){0,2}(?:(?:s[aą]|zostaj[aą]|zostan[aą]|zosta[lł]y?)\s+)?odwo[lł]an|""" +
        """skr[oó]c\p{L}*\s+(?:\p{L}+\s+){0,3}nie\s+(?:b[eę]dzie\s+)?obowi[aą]z""")
    private val MINUTES = Regex("(\\d{2})\\s*(-\\s*)?(min\\b|minut)")
    // Część klas: "dla klas", "klasy 1", "1A", "I B" w tym samym zdaniu, ale nie "konferencja klasyfikacyjna".
    private val PARTIAL = Regex("(?i:klas(?!yfik)|grup|rocznik)|\\b[1-5]\\s?(?!h\\b)\\p{L}\\b|\\b(I{1,3}|IV|V)\\s?\\p{Lu}\\b")
    // Kropka po liczbie to numer lekcji ("od 9. lekcji"), ale nie godzina ("od 9.40", "do 10.35").
    private val NOT_SUSPENDED = Regex("nie\\s+(?:(?:s[aą]|b[eę]d[aą]|zostan[aą])\\s+)?(?:odwo[lł]an|zawieszon|zwolnien)")
    private val SUSPENDED = Regex("(zawieszon\\p{L}*|odwo[lł]an\\p{L}*|nie\\s+odb[eę]d[aą]\\s+si[eę]|zwolnien\\p{L}*)\\s+(\\p{L}+\\s+){0,2}od\\s+(\\d{1,2})\\s*(h|\\.(?!\\d)|-?ej|\\s*godz\\p{L}*\\s+lekcyjn|\\s*lekcji)")
    private val UNTIL = Regex("zaj[eę]cia\\s+(odb[eę]d[aą]\\s+si[eę]\\s+|trwaj[aą]\\s+|b[eę]d[aą]\\s+(?:trwa[lł]y\\s+)?)?(?:tylko\\s+)?do\\s+(\\d{1,2})\\s*(h|\\.(?!\\d)|\\s*godz\\p{L}*\\s+lekcyjn|\\s*lekcji)")
    private val DISMISSED_AFTER = Regex("""\buczniowie\s+(?:(?:s[aą]|zostaj[aą]|zostan[aą]|b[eę]d[aą])\s+)?zwolnieni\s+(?:do\s+domu\s+)?po\s+(\d{1,2})\s+lekcji\b""")
    private val SUSPENDED_REVERSED = Regex("""\bod\s+(\d{1,2})\s*(?:h|-?ej)?\s*(?:godz\p{L}*\s+)?lekc\p{L}*\s+(?:zaj[eę]cia\s+)?(?:(?:zostaj[aą]|zostan[aą]|s[aą]|b[eę]d[aą])\s+)?(?:zawieszon|odwo[lł]an)""")
    // "[.:]", a nie "[:.]": Android czyta "[:" jako początek "[:alpha:]" i odrzuca cały wzorzec (AndroidRegexTest).
    private const val CLOCK = """(?:godz\p{L}*\s+)?(\d{1,2})[.:](\d{2})(?![\d.:]\d|\d)"""
    private const val CLASSES = """(?:zaj[eę]cia|lekcje)"""
    private const val CANCELLED = """(?:zawieszon|odwo[lł]an)\p{L}*"""
    private val CLASS_WORD = Regex("""\b$CLASSES\b(?!\s+(?:dyre|nauczyciel))""")   // "Zajęcia dyrektora" to tylko jego lekcje.
    private val SUSPENDED_AT = listOf(
        // "Zajęcia od godz. 11:40 zostają zawieszone" - ten sam szyk co przy numerze lekcji.
        Regex("""$CLASSES\s+od\s+$CLOCK\s+(?:(?:zostaj[aą]|zostan[aą]|s[aą]|b[eę]d[aą])\s+)?$CANCELLED"""),
        Regex("""\bod?\s+$CLOCK\s+$CLASSES\s+(?:(?:zostaj[aą]|zostan[aą]|s[aą]|b[eę]d[aą])\s+)?$CANCELLED"""),
        Regex("""$CANCELLED\s+(?:$CLASSES\s+)?od\s+$CLOCK"""),
        Regex("""$CLASSES\s+(?:odb[eę]d[aą]\s+si[eę]\s+|trwaj[aą]\s+|b[eę]d[aą]\s+(?:trwa[lł]y\s+)?)?(?:tylko\s+)?do\s+$CLOCK""")
    )
    // "Dla wszystkich klas", "cała szkoła" - wszyscy, a nie część klas.
    private val ALL_CLASSES = Regex("(?i)(?:\\bdla\\s+)?(?:wszystk\\p{L}*\\s+(klas\\p{L}*|uczni\\p{L}*|oddzia[lł]\\p{L}*)|ca[lł]\\p{L}*\\s+szko[lł]\\p{L}*)")
    /** Wydarzenia, od których szkoła zaczyna informację: "Dzień Otwarty - zajęcia do 5 lekcji". */
    private const val EVENT = "dzie[nń]|[sś]wi[eę]to|obchody|uroczysto[sś][cć]|akademia|apel|koncert|mecz|egzaminy?|matur[ay]|zebranie|spotkanie|" +
        "wywiad[oó]wka|konferencja|klasyfikacja|szkolenie|posiedzenie|rada|rekolekcje|wigilia|jase[lł]ka|po[zż]egnanie|zako[nń]czenie|rozpocz[eę]cie|pogrzeb|" +
        "ewakuacja|pr[oó]ba\\s+ewakuacji|przerwa|remont|prace|awaria|brak|upa[lł]y?|mr[oó]z|zmiana|og[lł]oszenie|wybory|wizyta|wizytacja|festyn|bal|fina[lł]|jubileusz"
    // Tu kończy się przyczyna. Przymiotnik zostaje przy rzeczowniku: "z powodu awarii | dodatkowe zajęcia", "… | wybrani uczniowie".
    private const val AFTER_REASON = """\b(?:(?:\p{L}+(?:[kg]i|(?!i)\p{L})e\s+)?(?:zaj[eę]cia|lekcje)|(?:(?:\p{L}+(?:ani|eni|ali|[cdt]ni|[dr]si|[aą]cy)|niekt[oó]rzy)\s+)?uczniowie|""" +
        """wszystk|wszyscy|zawieszon|odwo[lł]an|zwolnien|nie\s+odb[eę]d|(?:od|do|po|o)\s+(?:godz|\d))"""
    // Przyczyna ("Z powodu awarii wody zajęcia…") i nagłówek z wydarzeniem nie mówią, kogo dotyczy zmiana.
    private val REASON = Regex("""(?i)(?:\b(?:z\s+powodu|ze\s+wzgl[eę]d\p{L}+|z\s+uwagi|z\s+przyczyn|z\s+okazji|podczas|w\s+(?:zwi[aą]zku|wyniku|czasie|trakcie|dniu\s+(?:otwartym|nauczyciela|patrona|edukacji))|""" +
        """na\s+(?:skutek|polecenie|wniosek|pro[sś]b[eę]))|""" +
        """(?:^|[-–:,;(])\s*(?:\p{L}+[aey]\s+)?(?:$EVENT)(?!\p{L})).*?(?=$AFTER_REASON|$)""")
    // "Dla uczestników konkursu", "oprócz maturzystów" to też część szkoły ("dzwonki dla lekcji skróconych" - nie).
    private val ONLY_SOME = Regex("""(?i)\bdla\s+(?!wszystk|skr[oó]c|lekcj|zaj[eę]|dni)|\b(?:opr[oó]cz|pr[oó]cz|wyj[aą]tkiem|poza(?!\s+tym))\b""")
    private fun mentionsPart(text: String): Boolean = text.replace(ALL_CLASSES, "").let {
        PARTIAL.containsMatchIn(it) || ONLY_SOME.containsMatchIn(it.replace(REASON, " "))
    }

    private const val MONTH = "stycznia|lutego|marca|kwietnia|maja|czerwca|lipca|sierpnia|wrze[sś]nia|pa[zź]dziernika|listopada|grudnia"
    private val MONTHS = MONTH.split('|').map(::Regex)
    private val PUPIL_WORD = Regex("""\b(?:uczniowie|wszyscy)\b""")
    private val WORD = Regex("""[\p{L}\d]+""")
    /** Słowa, które niczego nie zawężają. Nowe ogólne sformułowanie szkoły dopisz tutaj i w teście. */
    private val GENERAL_WORD = Regex(listOf(
        """\d.*|od|do|po|przed|przez|na|o|w|we|z|ze|i|a|oraz|dla|[zż]e|i[zż]|nie|si[eę]|ju[zż]|te[zż]|tak[zż]e|r[oó]wnie[zż]|tylko|jednak|wed[lł]ug|wg|zgodnie|nr""",
        """s[aą]|b[eę]d[aą]|maj[aą]|trwaj[aą]|trwa[lł]y|zosta\p{L}+|odb[eę]d\p{L}+|odbywa\p{L}+|obowi[aą]zuj\p{L}+|informuj\p{L}+|przypomina\p{L}+|zawiadamia\p{L}+""",
        """uwaga|wa[zż]n\p{L}+|pilne|informacja|komunikat|decyzj\p{L}+|zarz[aą]dzeni\p{L}+|uprzejmie|prosz[eę]|prosimy|przekaz\p{L}+|niestety|wyj[aą]tkowo|wcze[sś]niej""",
        """wszystk\p{L}+|wszyscy|uczniowie|rodzice|zaj[eę][cć]\p{L}*|lekcj[aeię]|lekcyjn\p{L}+|dydaktyczn\p{L}+|wychowawcz\p{L}+|edukacyjn\p{L}+|stacjonarn\p{L}+|obowi[aą]zkow\p{L}+""",
        """zawieszon\p{L}*|odwo[lł]an\p{L}*|zwolnien\p{L}*|skr[oó]c\p{L}*|od(?:prac|rob|rab)\p{L}*|plan\p{L}*|rozk[lł]ad\p{L}*|domu|dom[oó]w""",
        """szk[oó][lł](?!eni)\p{L}*|nasz\p{L}+|zse|zespo[lł]u|elektronicznych|bydgoszczy|budynk\p{L}+|dyre\p{L}+|rad[ay]|pedagogiczn(?:a|[aą]|ej)""",
        """h|ej|b?r|min|minut\p{L}*|godz\p{L}*|w[lł][aą]cznie|ca[lł]\p{L}*|ko[nń]ca|roku|tydzie[nń]|tygodni\p{L}*|dni\p{L}*|dzie[nń]|dzi[sś]\p{L}*|jutr\p{L}*|tym|tych|tego""",
        """ostatni\p{L}*|najbli[zż]sz\p{L}+|bie[zż][aą]c\p{L}+|przysz[lł]\p{L}+|nast[eę]pn\p{L}+|[sś]wi[eę]t(?:a|o|em)""",
        """poniedzia\p{L}+|wtor\p{L}+|[sś]rod(?:a|y|[eę]|zie)|czwart\p{L}+|pi[aą]t\p{L}+|$MONTH"""
    ).joinToString("|"))
    // Bez "\b" przy krótkich spójnikach: na komputerze (testy) "ł" nie jest literą dla "\b" i "szkoła" dzieliłaby się na "a".
    private const val CONJUNCTION = """(?<!\p{L})(?:i|oraz|a|bo|gdy[zż]?|poniewa[zż])(?!\p{L})"""
    private val CLAUSE_BREAK = Regex("""[,;(]|$CONJUNCTION""")

    /**
     * Zawieszenie [change] dotyczy całej szkoły, gdy mowa o samych "zajęciach"/"lekcjach" (przy zwolnieniu - o "uczniach"),
     * a reszta tej części zdania to [GENERAL_WORD]. "Uczniowie oddający krew zwolnieni od 4 lekcji", "maturzyści", "zajęcia
     * z informatyki" i "SKS: zajęcia odwołane" to część szkoły - informację widać, ale lekcje zostają w planie.
     */
    private fun concernsEveryone(text: String, change: MatchResult): Boolean =
        clause(text, change)?.let { range -> WORD.findAll(text.substring(range)).all { GENERAL_WORD.matches(it.value) } } == true

    /** Część zdania, w której są [change] i "zajęcia" (albo "uczniowie"); null - nie mówi ani o jednych, ani o drugich. */
    private fun clause(text: String, change: MatchResult): IntRange? {
        val nouns = (if ("zwolnien" in change.value) PUPIL_WORD else CLASS_WORD).findAll(text).map { it.range }.toList()
        val noun = nouns.lastOrNull { it.first <= change.range.last } ?: nouns.firstOrNull() ?: return null
        val start = CLAUSE_BREAK.findAll(text.take(minOf(noun.first, change.range.first))).lastOrNull()?.range?.last?.plus(1) ?: 0
        val end = CLAUSE_BREAK.find(text, maxOf(noun.last, change.range.last) + 1)?.range?.first ?: text.length
        return start until end
    }

    private val CALLED_OFF = Regex("""zawiesz|odwo[lł]|nie\s+odb""")
    private val LASTING = Regex("""odb[eę]d|trwa""")
    private val END_GIVEN = Regex("""^\s*[-–]\s*\d{1,2}[.:]\d{2}(?!\.)|(?<!\p{L})do\s+(?:godz\p{L}*\s+)?\d""")

    /**
     * Czy po [change] nie ma zajęć do końca dnia. "Zajęcia do 3 lekcji odwołane" i "zajęcia do godz. 10:00 nie odbędą się" mówią o początku
     * dnia, a "zawieszone od godz. 8:00 do godz. 10:00" ma podany koniec: dawniej aplikacja odwoływała wtedy resztę dnia, która się odbywa.
     */
    private fun lastsTillEndOfDay(text: String, change: MatchResult): Boolean {
        val range = clause(text, change) ?: return false
        val after = text.substring(minOf(change.range.last + 1, range.last + 1), range.last + 1)
        if (CALLED_OFF.containsMatchIn(change.value)) return !END_GIVEN.containsMatchIn(after)
        // "Zajęcia do …" bez czasownika: koniec zajęć, chyba że zdanie je odwołuje albo skraca ("zajęcia do 5 lekcji skrócone").
        return LASTING.containsMatchIn(change.value) || !CALLED_OFF.containsMatchIn(text.substring(range)) && !SHORTENED_WORD.containsMatchIn(after)
    }

    /** Pierwsza zmiana według [rule], która dotyczy całej szkoły; null - zdanie o części uczniów albo jednych zajęciach. */
    private fun findForEveryone(rule: Regex, sentence: String): MatchResult? {
        val text = sentence.lowercase().replace(ALL_CLASSES, " ").replace(REASON, " ")
        return rule.findAll(text).firstOrNull { concernsEveryone(text, it) && lastsTillEndOfDay(text, it) }
    }

    private val TIME_LINE = Regex("(?m)^\\s*(\\d{1,2})\\s*(?:[.)]|\\s*lekcja|\\s*h)?\\s*[-–:]?\\s*(\\d{1,2})[.:](\\d{2})\\s*[-–]\\s*(\\d{1,2})[.:](\\d{2})")

    private val WEEKDAYS = listOf(
        java.time.DayOfWeek.MONDAY to Regex("poniedzia[lł]"), java.time.DayOfWeek.TUESDAY to Regex("\\bwtor"),
        java.time.DayOfWeek.WEDNESDAY to Regex("""(?<!\p{L})[sś]rod(?:[aą]|y|[eę]|zie)(?!\p{L})"""),   // nie "Dzień Środowiska"
        java.time.DayOfWeek.THURSDAY to Regex("\\bczwart(?:ek|k)"), java.time.DayOfWeek.FRIDAY to Regex("\\bpi[aą]t(?:ek|k)")   // nie "od czwartej", "po piątej lekcji"
    )
    // "W czwartek i piątek", "od poniedziałku do środy": wyliczenie albo zakres dni.
    private const val WEEKDAY = """(?:poniedzia[lł]\p{L}*|wtor\p{L}*|[sś]rod(?:[aą]|y|[eę]|zie)|czwart(?:ek|k)\p{L}*|pi[aą]t(?:ek|k)\p{L}*)"""
    private val WEEKDAY_LIST = Regex("""$WEEKDAY(?:\s*(?:,|[-–]|i|oraz|do)\s*(?:we?\s+)?$WEEKDAY)+""")
    // Dzień, miesiąc cyframi, rok, nazwa miesiąca: "20.11", "20.11.26", "20 listopada". Sam dzień: "18" w "18-20 listopada".
    private val DAY = Regex("""(\d{1,2})(?:\.(\d{1,2})(?:\.(\d{2,4}))?|\s+($MONTH))?""")
    // Data, zakres albo wyliczenie ze słowem przed nimi: "dnia 20.11", "od 16 listopada", "w dniach 18-20.11.2026 r.", "18 i 19.11".
    private val DATES = Regex("""(?<![\d.:])((?:\b(?:od|do|dni\p{L}+)\s+){0,3})((?:\d[\d.]*(?:\s+(?:$MONTH))?\s*(?:[-–,/]|do|i|oraz)\s*){0,30}""" +
        """\d{1,2}(?:\.\d{1,2}(?:\.\d{2,4})?(?![\d:])|\s+(?:$MONTH)))""")
    // "Odpracujemy je 28 listopada" to nie jest dzień zmiany.
    private val MADE_UP_LATER = Regex("""\bod(?:prac|rob|rab)\p{L}*.*""")

    /** Zdanie mówi o innym dniu niż [date] (dzień tygodnia albo data) - np. zapowiedź na piątek pod datą czwartku. */
    private fun aboutOtherDay(sentence: String, date: LocalDate?): Boolean {
        if (date == null) return false
        val l = sentence.lowercase().replace(MADE_UP_LATER, "")
            .replace(WEEKDAY_LIST) { list -> if (date.dayOfWeek in weekdays(list.value)) "" else list.value }
        return WEEKDAYS.any { (day, re) -> day != date.dayOfWeek && re.containsMatchIn(l) } ||
            DATES.findAll(l).any { m -> includes(date, m.groupValues[1], m.groupValues[2]) == false }
    }

    /** Dni z [list]: wymienione ("w czwartek i piątek") albo cały zakres ("od poniedziałku do środy"). */
    private fun weekdays(list: String): Set<java.time.DayOfWeek> {
        val days = WEEKDAYS.flatMap { (day, re) -> re.findAll(list).map { it.range.first to day } }.sortedBy { it.first }.map { it.second }
        if (" do " !in list && list.none { it in "-–" }) return days.toSet()
        return generateSequence(days.first()) { it.plus(1) }.take(7).takeWhile { it != days.last() }.toSet() + days.last()
    }

    /** Czy [dates] ("20.11", "18-20 listopada") po słowach [before] obejmują [date]; null - to godzina albo nazwa święta. */
    private fun includes(date: LocalDate, before: String, dates: String): Boolean? {
        val parts = DAY.findAll(dates).map { it.groupValues }.toList()
        val (_, lastDay, lastMonth, year, name) = parts.last()
        // Bez roku i słowa "dnia" zapis "12.10" to zwykle godzina.
        if (name.isEmpty() && year.isEmpty() && "dni" !in before && looksLikeTime(lastDay, lastMonth)) return null
        val days = parts.map { (_, day, month, _, monthName) ->
            nearest(date, day.toInt(), monthNumber(month, monthName) ?: monthNumber(lastMonth, name) ?: return null) ?: return null
        }
        return when {
            days.size > 1 -> if (dates.any { it in "-–" } || " do " in dates) date in days.first()..days.last() else date in days
            "od" in before -> date >= days.single()
            "do" in before -> date <= days.single()
            before.isEmpty() && SchoolCalendar.holiday(days.single()) != null -> null   // "Z okazji 11 listopada lekcje skrócone"
            else -> date == days.single()
        }
    }

    private fun monthNumber(digits: String, name: String): Int? =
        digits.toIntOrNull() ?: MONTHS.indexOfFirst { it.matches(name) }.takeIf { it >= 0 }?.plus(1)

    /** Taki dzień najbliżej [date]: w grudniu "4 stycznia" to już następny rok. null - nie ma takiej daty. */
    private fun nearest(date: LocalDate, day: Int, month: Int): LocalDate? = runCatching {
        val same = LocalDate.of(date.year, month, day)
        when {
            same < date.minusMonths(6) -> same.plusYears(1)
            same > date.plusMonths(6) -> same.minusYears(1)
            else -> same
        }
    }.getOrNull()

    /** Szkoła podaje godziny co 5 minut, więc "20.11" to data, a "12.10" godzina (chyba że zdanie mówi inaczej). */
    private fun looksLikeTime(hour: String, minute: String): Boolean =
        hour.toInt() in 6..20 && minute.length == 2 && minute.toInt() % 5 == 0

    private val HOUR_ABBREVIATION = Regex("""(?i)\bgodz\.\s*(?=\d)""")
    private val DAY_ABBREVIATION = Regex("""(?i)\bdn\.\s*(?=\d)""")
    private val YEAR_ABBREVIATION = Regex("""(?<=[\d\s])(b?r)\.(?=\s+\p{Ll})""")
    private val LESSON_ORDINAL = Regex("""(?i)\b(\d{1,2})\.(?=\s+(?:lekcj|godz\p{L}*\s+lekcyjn|h\b))""")
    private val SENTENCE_END = Regex("[.!?\\n]+(?=\\s|$)|\\n")
    private val SHORTENED_WORD = Regex("(?i)skr[oó]con\\p{L}*")
    private val LESSON_HOUR = Regex("(?i)(\\d{1,2})\\s*h\\b")

    /** [date] - dzień, pod którym jest informacja; zdania o innym dniu są pomijane. */
    fun detect(text: String?, date: LocalDate? = null): Day? {
        val raw = text?.takeIf { it.isNotBlank() } ?: return null
        val sentences = raw.replace(HOUR_ABBREVIATION, "godz ")
            // "Dn. 20.11", "20.11.2026 r. zajęcia", "20 listopada br. zajęcia": kropka skrótu nie kończy zdania.
            .replace(DAY_ABBREVIATION, "dnia ").replace(YEAR_ABBREVIATION, "$1")
            .replace(LESSON_ORDINAL, "$1")
            .split(SENTENCE_END).map { it.trim() }.filter { it.isNotEmpty() }
            .filterNot { aboutOtherDay(it, date) }
        // Zaprzeczenie liczy się tylko w zdaniach o tym dniu: "W piątek lekcje nie będą skrócone" pod datą czwartku
        // nie kasuje skrócenia czwartku. "Skrócony plan nie obowiązuje klas piątych" też nie - to tylko część szkoły.
        val negated = sentences.any { NEGATION.containsMatchIn(it.lowercase()) && !mentionsPart(it.replace(SHORTENED_WORD, "")) }
        val shortSentences = if (negated) emptyList() else sentences.filter { SHORT.containsMatchIn(it.lowercase()) }
        val shortened = shortSentences.isNotEmpty()
        val partial = shortSentences.any { mentionsPart(it.replace(SHORTENED_WORD, "")) }

        val suspended = sentences.firstNotNullOfOrNull { s ->
            val l = s.lowercase()
            if (NOT_SUSPENDED.containsMatchIn(l)) return@firstNotNullOfOrNull null
            if (mentionsPart(s.replace(LESSON_HOUR, ""))) return@firstNotNullOfOrNull null
            findForEveryone(SUSPENDED, s)?.groupValues?.get(3)?.toIntOrNull()
                ?: findForEveryone(UNTIL, s)?.groupValues?.get(2)?.toIntOrNull()?.plus(1)
                ?: findForEveryone(DISMISSED_AFTER, s)?.groupValues?.get(1)?.toIntOrNull()?.plus(1)
                ?: findForEveryone(SUSPENDED_REVERSED, s)?.groupValues?.get(1)?.toIntOrNull()
        }?.takeIf { it in 0..12 }
        val suspendedAt = sentences.firstNotNullOfOrNull { s ->
            val l = s.lowercase()
            if (NOT_SUSPENDED.containsMatchIn(l) || mentionsPart(s)) return@firstNotNullOfOrNull null
            SUSPENDED_AT.firstNotNullOfOrNull { findForEveryone(it, s) }?.let { match ->
                val (hour, minute) = match.destructured
                val isClock = ':' in match.value || looksLikeTime(hour, minute)   // "Od 18.11" to data, a nie godzina 18:11.
                if (isClock && hour.toInt() in 0..23 && minute.toInt() in 0..59) LocalTime.of(hour.toInt(), minute.toInt()) else null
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

    /** Dopisek w wierszu planu (wyjaśnienie jest w nagłówku dnia): "skrócona · zwykle 08:55-09:40", "zawieszona". */
    fun rowLabel(s: Lesson.Shortened): String? = when {
        s.suspended -> "zawieszona"
        s.timesChanged -> "skrócona · zwykle ${DateTexts.hours(s.regularFrom, s.regularTo)}"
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
