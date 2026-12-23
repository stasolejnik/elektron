package pl.zse.bydgoszcz.elektron.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/**
 * Dni bez zajęć w szkole w Bydgoszczy (województwo kujawsko-pomorskie). Strona szkoły pokazuje stały
 * plan tygodnia także w święta i ferie - bez tego aplikacja przypominała o lekcjach, pokazywała
 * powiadomienie na żywo i "następną lekcję" np. 11 listopada.
 *
 * Reguły (rozporządzenie MEN w sprawie organizacji roku szkolnego i ustawa o dniach wolnych od pracy):
 *  - Dzień Edukacji Narodowej, 14 października (art. 74 Karty Nauczyciela: dzień wolny od zajęć lekcyjnych),
 *  - święta ustawowe (Wielkanoc i Boże Ciało liczone z daty Wielkanocy, Wigilia od 2025 r.),
 *  - zimowa przerwa świąteczna 23-31 grudnia (od 22 grudnia, gdy wypada w poniedziałek),
 *  - wiosenna przerwa świąteczna od czwartku przed Wielkanocą do wtorku po niej,
 *  - wakacje od dnia po zakończeniu zajęć - w najbliższy piątek po 20 czerwca, a gdy czwartek przed nim
 *    jest świętem (Boże Ciało), w środę - do 31 sierpnia; gdy 1 września wypada w piątek albo sobotę,
 *    do najbliższego poniedziałku,
 *  - ferie zimowe z tabeli [WINTER_BREAKS] (ustala je MEN co roku dla województw).
 *
 * Dni wolne ustalane przez dyrektora szkoły nie są tu znane - szkoła ogłasza je na stronie zastępstw.
 */
object SchoolCalendar {
    /** Wspólny zakres wyszukiwania następnej lekcji obejmuje również ferie z oboma weekendami. */
    const val LOOKAHEAD_DAYS = 21L

    fun schoolDaysFrom(start: LocalDate): Sequence<LocalDate> =
        generateSequence(start) { it.plusDays(1) }.filter {
            it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY && !isDayOff(it)
        }

    /** Czy w ciągu tygodnia od [today] jest dzień nauki: pusty plan znaczy wtedy, że go nie pobrano, a nie że są wakacje. */
    fun schoolSoon(today: LocalDate): Boolean = schoolDaysFrom(today).first() < today.plusDays(7)

    const val CLASS_FINISHED = "Zajęcia tej klasy już się skończyły"

    /**
     * Ferie zimowe w kujawsko-pomorskim (od, do włącznie) wg komunikatów MEN na gov.pl.
     * Na kolejny rok szkolny trzeba dopisać nowy termin (MEN ogłasza je z wyprzedzeniem).
     * 2026/2027: https://www.gov.pl/web/edukacja/terminy-ferii-zimowych-w-roku-szkolnym-20262027
     * 2027/2028: https://www.gov.pl/web/edukacja/terminy-ferii-zimowych-w-roku-szkolnym-20272028
     */
    private val WINTER_BREAKS = listOf(
        LocalDate.of(2027, 2, 15) to LocalDate.of(2027, 2, 28),   // 2026/2027
        LocalDate.of(2028, 1, 17) to LocalDate.of(2028, 1, 30)    // 2027/2028
    )

    /** Dlaczego tego dnia nie ma zajęć (np. "Święto Niepodległości"); null - zwykły dzień. Weekendy pomijane. */
    fun dayOff(date: LocalDate): String? {
        if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) return null
        holiday(date)?.let { return it }
        // Nie w holiday(): to nie święto ustawowe, tylko dzień bez lekcji. Strona szkoły nie miała 14.10.2026 zastępstw,
        // a stały plan pokazywał lekcje, więc przychodziły przypomnienia.
        if (date.month == Month.OCTOBER && date.dayOfMonth == 14) return "Dzień Edukacji Narodowej"
        if (date.month == Month.DECEMBER && (date.dayOfMonth >= 23 ||
                date.dayOfMonth == 22 && date.dayOfWeek == DayOfWeek.MONDAY)) return "Zimowa przerwa świąteczna"
        val easter = easter(date.year)
        if (!date.isBefore(easter.minusDays(3)) && !date.isAfter(easter.plusDays(2))) return "Wiosenna przerwa świąteczna"
        if (WINTER_BREAKS.any { (from, to) -> !date.isBefore(from) && !date.isAfter(to) }) return "Ferie zimowe"
        if (isSummerBreak(date)) return "Wakacje"
        return null
    }

    /**
     * Czy reguła "lekcja się odbywa" uwzględnia dni wolne. Testy jednostkowe budują lekcje na prawdziwe
     * "dziś", więc gradle wyłącza kalendarz (elektron.schoolCalendar=off) - inaczej padałyby w święta.
     */
    @Volatile internal var enabled: Boolean = System.getProperty("elektron.schoolCalendar") != "off"

    fun isDayOff(date: LocalDate): Boolean = enabled && dayOff(date) != null

    /**
     * Klasy programowo najwyższe technikum (w ZSE piąte, "5A", "5D"...): zajęcia kończą się w ostatni piątek
     * kwietnia (rozporządzenie MEN), potem matury. Strona szkoły pokazuje ich plan dalej - bez tego maturzyści
     * dostawali w maju i czerwcu przypomnienia i powiadomienie na żywo.
     */
    fun finalYearEnd(year: Int): LocalDate = LocalDate.of(year, 4, 30).with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))

    private val FINAL_CLASS = Regex("^5\\p{L}")

    /** Klasa [className] skończyła już zajęcia w tym roku szkolnym (maturzyści po ostatnim piątku kwietnia). */
    fun classFinished(className: String?, date: LocalDate): Boolean =
        enabled && className != null && FINAL_CLASS.containsMatchIn(className.trim()) &&
            date.isAfter(finalYearEnd(date.year)) && date.isBefore(schoolYearStart(date.year))

    /** Czy tabela ferii ma termin na rok szkolny zaczynający się we wrześniu [startYear] (test pilnuje dopisania). */
    internal fun hasWinterBreak(startYear: Int): Boolean =
        WINTER_BREAKS.any { (from, _) -> from.isAfter(LocalDate.of(startYear, 9, 1)) && from.isBefore(LocalDate.of(startYear + 1, 6, 1)) }

    /** Święta ustawowo wolne od pracy w dni robocze. */
    internal fun holiday(date: LocalDate): String? {
        val easter = easter(date.year)
        return when {
            date.month == Month.JANUARY && date.dayOfMonth == 1 -> "Nowy Rok"
            date.month == Month.JANUARY && date.dayOfMonth == 6 -> "Trzech Króli"
            date == easter.plusDays(1) -> "Poniedziałek Wielkanocny"
            date.month == Month.MAY && date.dayOfMonth == 1 -> "Święto Pracy"
            date.month == Month.MAY && date.dayOfMonth == 3 -> "Święto Konstytucji 3 Maja"
            date == easter.plusDays(60) -> "Boże Ciało"
            date.month == Month.AUGUST && date.dayOfMonth == 15 -> "Wniebowzięcie NMP"
            date.month == Month.NOVEMBER && date.dayOfMonth == 1 -> "Wszystkich Świętych"
            date.month == Month.NOVEMBER && date.dayOfMonth == 11 -> "Święto Niepodległości"
            date.month == Month.DECEMBER && date.dayOfMonth == 24 && date.year >= 2025 -> "Wigilia"
            date.month == Month.DECEMBER && date.dayOfMonth in 25..26 -> "Boże Narodzenie"
            else -> null
        }
    }

    /** Wakacje: od dnia po zakończeniu zajęć do dnia przed początkiem roku szkolnego. */
    private fun isSummerBreak(date: LocalDate): Boolean =
        date.isAfter(schoolYearEnd(date.year)) && date.isBefore(schoolYearStart(date.year))

    /**
     * Ostatni dzień zajęć (rozporządzenie MEN w sprawie organizacji roku szkolnego): najbliższy piątek
     * po 20 czerwca, a gdy czwartek przed nim jest dniem wolnym - środa. Dawniej ostatni piątek czerwca:
     * w latach takich jak 2028 (zajęcia do 23.06) dni 26-30 czerwca liczyły się jako dni nauki.
     */
    fun schoolYearEnd(year: Int): LocalDate {
        val friday = LocalDate.of(year, 6, 20).with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
        return if (holiday(friday.minusDays(1)) != null) friday.minusDays(2) else friday
    }

    /** 1 września, a gdy wypada w piątek albo sobotę - najbliższy poniedziałek. */
    fun schoolYearStart(year: Int): LocalDate {
        val first = LocalDate.of(year, 9, 1)
        return if (first.dayOfWeek == DayOfWeek.FRIDAY || first.dayOfWeek == DayOfWeek.SATURDAY)
            first.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) else first
    }

    /** Wielkanoc (algorytm Gaussa w wersji Meeusa/Jonesa/Butchera, kalendarz gregoriański). */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}
