package pl.zse.bydgoszcz.elektron.domain.model

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * Eksport planu lekcji do pliku kalendarza (iCalendar, RFC 5545): same lekcje z planu klasy,
 * z grupami użytkownika - bez zastępstw i bez notatek.
 *
 * Strona szkoły ma jeden plan tygodnia, a aplikacja trzyma w bazie kilka tygodni naprzód. Dni z tygodni
 * zapisanych w bazie biorą lekcje z bazy, dalsze - z ostatniego zapisanego tygodnia (ten sam dzień tygodnia).
 * Pomijane są dni wolne znane aplikacji ([SchoolCalendar]: święta, przerwy świąteczne, ferie, wakacje)
 * i dni po zakończeniu zajęć klas maturalnych.
 *
 * Godziny w UTC (sufiks Z) - bez definicji strefy w pliku, którą część kalendarzy czyta źle.
 * UID zależy tylko od klasy, dnia i numeru lekcji, więc ponowny import tego samego zakresu w kalendarzach,
 * które to obsługują, aktualizuje wydarzenia zamiast je dublować.
 */
object CalendarExport {

    enum class Range { WEEK, FOUR_WEEKS, SCHOOL_YEAR }

    /** Lekcja w kalendarzu (już po rzutowaniu na datę). */
    data class Event(
        val uid: String,
        val date: LocalDate,
        val number: Int,
        val start: Instant,
        val end: Instant,
        val summary: String,
        val location: String?,
        val description: String
    )

    val SCHOOL_ZONE: ZoneId = AppClock.schoolZone

    /** Pierwszy dzień eksportu: dziś, a w weekend - najbliższy poniedziałek. */
    fun startDate(today: LocalDate): LocalDate = when (today.dayOfWeek) {
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        else -> today
    }

    /** Ostatni dzień zakresu [range] (włącznie), licząc od [today]. */
    fun endDate(range: Range, today: LocalDate, className: String?): LocalDate {
        val start = startDate(today)
        val friday = start.with(DayOfWeek.FRIDAY)
        return when (range) {
            Range.WEEK -> friday
            Range.FOUR_WEEKS -> friday.plusWeeks(3)
            Range.SCHOOL_YEAR -> {
                // Koniec bieżącego roku szkolnego; po wakacyjnym końcu zajęć - kolejnego.
                val year = if (start.isAfter(SchoolCalendar.schoolYearEnd(start.year))) start.year + 1 else start.year
                val end = SchoolCalendar.schoolYearEnd(year)
                val finalYear = className?.trim()?.let { FINAL_CLASS.containsMatchIn(it) } == true
                if (finalYear) SchoolCalendar.finalYearEnd(year).takeIf { !it.isBefore(start) } ?: end else end
            }
        }
    }

    private val FINAL_CLASS = Regex("^5\\p{L}")

    /** Dni nauki od [from] do [to] włącznie: bez weekendów, dni wolnych i dni po końcu zajęć klasy. */
    fun schoolDays(from: LocalDate, to: LocalDate, className: String?): List<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
            .filter { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
            .filter { !SchoolCalendar.isDayOff(it) && !SchoolCalendar.classFinished(className, it) }
            .toList()

    /**
     * Lekcje na dni [days]: z [stored] (lekcje z bazy, już przefiltrowane do grup użytkownika), a dla tygodni,
     * których w bazie nie ma - z ostatniego zapisanego tygodnia. Zastępstwa są zdejmowane.
     */
    fun project(stored: List<Lesson>, days: List<LocalDate>): List<Lesson> {
        if (stored.isEmpty()) return emptyList()
        // Nowego planu nie cofamy do wcześniejszych tygodni, nawet gdy w bazie jest luka.
        val weeks = stored.groupBy { it.date.with(DayOfWeek.MONDAY) }
            .mapValues { (_, rows) -> rows.groupBy { it.date.dayOfWeek } }
            .toMap(java.util.TreeMap())
        return days.flatMap { day ->
            val template = weeks.floorEntry(day.with(DayOfWeek.MONDAY))?.value ?: return@flatMap emptyList()
            template[day.dayOfWeek].orEmpty().mapNotNull { entry ->
                // Ukrycie dotyczy jednej daty, nie kolejnych tygodni z tego samego szablonu.
                if (entry.date == day && entry.hidden) return@mapNotNull null
                val base = if (entry.date == day) entry else entry.copy(
                    id = "${entry.classId}|${day.toEpochDay()}|${entry.number}", date = day
                )
                base.regular().copy(substitution = null, substitutions = emptyList(), possibleSubstitutions = emptyList(),
                    personalDayOff = false, hidden = false, note = null)
            }.sortedBy { it.number }
        }
    }

    fun events(lessons: List<Lesson>, styles: Map<String, SubjectStyle> = emptyMap()): List<Event> =
        lessons.map { lesson ->
            val groups = lesson.groups
            val subjects = groups.map { subjectLine(it, styles) }.distinct()
            val rooms = groups.mapNotNull { it.room?.trim()?.takeIf(String::isNotEmpty) }.distinct()
            val description = buildList {
                add("Lekcja ${lesson.number}, ${lesson.timeFrom}-${lesson.timeTo}" +
                    (ClassNames.shortName(lesson.className).takeIf(String::isNotBlank)?.let { " · klasa $it" } ?: ""))
                groups.forEach { group ->
                    val parts = buildList {
                        if (groups.size > 1) add(subjectLine(group, styles))
                        group.room?.trim()?.takeIf(String::isNotEmpty)?.let { add("s. $it") }
                        (group.teacherFullName?.let(TeacherNames::display) ?: group.teacherCode
                            ?: JointGroups.describe(group.classRef, lesson.className))?.let { add(it) }
                    }
                    if (parts.isNotEmpty()) add(parts.joinToString(" · "))
                }
                add("Plan lekcji z eLektronu, bez zastępstw.")
            }.joinToString("\n")
            Event(
                uid = "${uidPart(lesson.className)}-${lesson.date.format(DAY)}-${lesson.number}@elektron.zse.bydgoszcz.pl",
                date = lesson.date,
                number = lesson.number,
                start = lesson.date.atTime(lesson.timeFrom).atZone(SCHOOL_ZONE).toInstant(),
                end = lesson.date.atTime(lesson.timeTo).atZone(SCHOOL_ZONE).toInstant(),
                summary = subjects.joinToString(" / ").ifEmpty { "Lekcja" },
                location = rooms.takeIf { it.isNotEmpty() }?.joinToString(", ") { "s. $it" },
                description = description
            )
        }

    private fun subjectLine(group: LessonGroup, styles: Map<String, SubjectStyle>): String {
        val name = SubjectStyles.displayName(group.subject, styles) ?: "Lekcja"
        val label = LessonGroups.parse(group.subject)?.label?.let(LessonGroups::displayLabel)
        return if (label != null) "$name · $label" else name
    }

    private fun uidPart(className: String): String =
        ClassNames.shortName(className).filter { it.isLetterOrDigit() }.ifEmpty { "klasa" }

    /**
     * Plik .ics. [reminderMinutes] - przypomnienie przed każdą lekcją (null - bez przypomnień).
     * Linie zakończone CRLF i łamane po 75 bajtach UTF-8, jak wymaga RFC 5545.
     */
    fun ics(events: List<Event>, calendarName: String, now: Instant, reminderMinutes: Int? = null): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//eLektron//Plan lekcji//PL",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
            "X-WR-CALNAME:${escape(calendarName)}",
            "X-WR-TIMEZONE:${SCHOOL_ZONE.id}"
        )
        val stamp = STAMP.format(now)
        events.forEach { e ->
            lines += "BEGIN:VEVENT"
            lines += "UID:${e.uid}"
            lines += "DTSTAMP:$stamp"
            lines += "DTSTART:${STAMP.format(e.start)}"
            lines += "DTEND:${STAMP.format(e.end)}"
            lines += "SUMMARY:${escape(e.summary)}"
            e.location?.let { lines += "LOCATION:${escape(it)}" }
            lines += "DESCRIPTION:${escape(e.description)}"
            lines += "TRANSP:OPAQUE"
            if (reminderMinutes != null && reminderMinutes > 0) {
                lines += "BEGIN:VALARM"
                lines += "ACTION:DISPLAY"
                lines += "DESCRIPTION:${escape(e.summary)}"
                lines += "TRIGGER:-PT${reminderMinutes}M"
                lines += "END:VALARM"
            }
            lines += "END:VEVENT"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("") { fold(it) + "\r\n" }
    }

    /** Tekst w wartości: ukośnik, średnik, przecinek i nowa linia poprzedzone ukośnikiem (RFC 5545, 3.3.11). */
    internal fun escape(text: String): String = buildString {
        Rooms.plain(text).replace("\r\n", "\n").forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                ';' -> append("\\;")
                ',' -> append("\\,")
                '\n' -> append("\\n")
                '\r' -> append("\\n")
                else -> append(c)
            }
        }
    }

    /** Linia dłuższa niż 75 bajtów: kolejne części od spacji, bez dzielenia znaków wielobajtowych. */
    internal fun fold(line: String): String {
        if (line.toByteArray(Charsets.UTF_8).size <= 75) return line
        val out = StringBuilder()
        var bytes = 0
        var limit = 75
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > limit) {
                out.append("\r\n ")
                bytes = 0
                limit = 74 // spacja na początku kontynuacji też się liczy
            }
            out.appendCodePoint(cp)
            bytes += size
            i += chars
        }
        return out.toString()
    }

    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
}
