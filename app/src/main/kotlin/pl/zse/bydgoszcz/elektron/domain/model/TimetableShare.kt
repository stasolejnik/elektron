package pl.zse.bydgoszcz.elektron.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimetableShare {
    private val dateFormat = DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy", Locale.forLanguageTag("pl-PL"))
    private val shortDateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun text(date: LocalDate, lessons: List<Lesson>, styles: Map<String, SubjectStyle> = emptyMap()): String {
        val day = lessons.filter { it.date == date }.sortedBy { it.number }
        return Rooms.plain(buildString {
            append("Plan dnia")
            day.firstOrNull()?.className?.let { append(" · $it") }
            append("\n${date.format(dateFormat)}\n")
            appendLessons(date, day, styles)
        }.trimEnd())
    }

    fun weekText(anchor: LocalDate, lessons: List<Lesson>, styles: Map<String, SubjectStyle> = emptyMap()): String {
        val monday = anchor.with(DayOfWeek.MONDAY)
        val week = lessons.filter { it.date >= monday && it.date <= monday.plusDays(4) }
            .sortedWith(compareBy({ it.date }, { it.number }))
        return Rooms.plain(buildString {
            append("Plan tygodnia")
            week.firstOrNull()?.className?.let { append(" · $it") }
            append("\n${monday.format(shortDateFormat)}-${monday.plusDays(4).format(shortDateFormat)}\n")
            (0L..4L).forEach { offset ->
                val date = monday.plusDays(offset)
                append("\n${date.format(dateFormat)}\n")
                appendLessons(date, week.filter { it.date == date }, styles)
            }
        }.trimEnd())
    }

    private fun StringBuilder.appendLessons(date: LocalDate, lessons: List<Lesson>, styles: Map<String, SubjectStyle>) {
        val reason = when {
            lessons.any { it.personalDayOff } -> "Dzień wolny w moim planie"
            SchoolCalendar.classFinished(lessons.firstOrNull()?.className, date) -> SchoolCalendar.CLASS_FINISHED
            SchoolCalendar.isDayOff(date) -> "Dzień wolny · ${SchoolCalendar.dayOff(date)}"
            else -> null
        }
        if (reason != null) {
            append("\n$reason\n")
            return
        }
        val visible = lessons.filterNot { it.hidden }
        if (lessons.isEmpty()) append("\nBrak zapisanych lekcji w tym dniu.\n")
        else if (visible.isEmpty()) append("\nBrak widocznych lekcji w tym dniu.\n")
        // Skrócone lekcje jak w nagłówku dnia w planie - bez tego inne godziny wyglądały w wysłanym planie na zwykłe.
        if (visible.any { it.shortened?.timesChanged == true || it.shortened?.uncertain == true })
            ShortenedLessons.dayHeader(visible)?.let { (title, text) -> append("\n$title\n$text\n") }
        visible.forEach { lesson ->
            if (lesson.shortened?.suspended == true) {
                append("\n${lesson.number}. Zajęcia zawieszone\n")
                return@forEach
            }
            append("\n${lesson.number}. ${lesson.timeFrom}-${lesson.timeTo}\n")
            lesson.groups.forEach { group ->
                append(SubjectStyles.displayName(group.subject, styles) ?: "Lekcja")
                LessonGroups.parse(group.subject)?.label?.let { append(" · ${LessonGroups.displayLabel(it)}") }
                group.room?.let { append(" · s. $it") }
                (group.teacherFullName ?: group.teacherCode ?: JointGroups.describe(group.classRef, lesson.className))
                    ?.let { append(" · $it") }
                append('\n')
            }
            val release = SubstitutionDisplay.groupRelease(lesson)
            release?.let { append("Zmiana: ${it.description}\n") }
            val shown = release?.lesson ?: lesson
            val part = SubstitutionDisplay.groupSubstitution(shown)
            part?.changes?.forEach { append("Zmiana: $it\n") }
            if (part == null) shown.substitution?.let { sub ->
                append("Zmiana: ${SubstitutionDisplay.headline(sub)}")
                SubstitutionDisplay.place(sub)?.let { append(" · $it") }
                append('\n')
                SubstitutionDisplay.notes(sub)?.let { append("$it\n") }
            }
            lesson.note?.let { append("$it\n") }
        }
    }
}
