package pl.zse.bydgoszcz.elektron.domain.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Powiadomienie na żywo (Ustawienia -> Powiadomienia): w dni lekcyjne od [LEAD_MINUTES] min przed
 * pierwszą lekcją do końca ostatniej - co trwa, co dalej, zastępstwa i notatki. Czysta logika:
 * treść w danej chwili ([content]) i najbliższa granica, przy której treść się zmienia ([nextChange]).
 *
 * Stan "teraz" z tej samej reguły co strona główna i widżety ([LessonClock]): lekcje, z których
 * klasa jest zwolniona, nie trwają i nie są następne. Odliczanie pokazuje chronometr powiadomienia
 * (do [Content.countdownTo]), więc treść zmienia się tylko na granicach lekcji i przerw.
 * Lekcje muszą być po filtrze grup. Zastępstwo: najpierw nauczyciel (jak wszędzie poza widokiem Dzień).
 */
object LiveLesson {

    const val LEAD_MINUTES = 15L
    private const val NOTE_PREVIEW = 80

    enum class Phase {
        /** Przed pierwszą lekcją dnia (od [LEAD_MINUTES] min). */
        BEFORE,
        LESSON,
        /** Krótka przerwa między lekcjami (jak w [LessonClock]). */
        BREAK,
        /** Okienko - dłuższa luka między lekcjami. */
        GAP
    }

    data class Content(
        val phase: Phase,
        /** Etykieta odliczania przy chronometrze: "Do przerwy", "Do okienka", "Do końca lekcji", "Do lekcji". */
        val title: String,
        /** Chwila, do której odlicza chronometr (koniec lekcji albo początek następnej). */
        val countdownTo: LocalDateTime,
        /** Początek odcinka (lekcji, przerwy, okienka, czasu przed lekcjami) - do paska postępu. */
        val progressFrom: LocalDateTime,
        /** Zwinięta treść, np. "Teraz: 7. j.niemiecki · s. 104" albo "Przerwa, potem: 7. j.niemiecki · s. 104". */
        val text: String,
        /** Rozwinięta treść - kolejne linie (zastępstwo, notatka, co dalej). */
        val lines: List<String>,
        /** Lekcja otwierana po dotknięciu (trwająca albo najbliższa). */
        val target: LessonTarget,
        /** Trwająca albo następna lekcja ma notatkę użytkownika. */
        val hasNote: Boolean,
        /** Koniec okna powiadomienia (koniec ostatniej lekcji) - zabezpieczenie przed zostaniem na noc. */
        val windowEnd: LocalDateTime
    ) {
        /** Postęp odcinka 0..1 w chwili [now]. */
        fun progress(now: LocalDateTime): Float {
            val total = Duration.between(progressFrom, countdownTo).seconds.coerceAtLeast(1)
            return Duration.between(progressFrom, now).seconds.coerceIn(0, total).toFloat() / total
        }
    }

    /** Okno powiadomienia w dniu [date]: od [LEAD_MINUTES] min przed pierwszą do końca ostatniej lekcji, która się odbywa. */
    fun window(lessons: List<Lesson>, date: LocalDate): Pair<LocalDateTime, LocalDateTime>? {
        val held = lessons.filter { it.date == date && SubstitutionDisplay.takesPlace(it) }
        if (held.isEmpty()) return null
        return date.atTime(held.minOf { it.timeFrom }).minusMinutes(LEAD_MINUTES) to date.atTime(held.maxOf { it.timeTo })
    }

    /** Treść w chwili [now]; null - poza oknem (przed, po lekcjach, dzień bez lekcji). */
    fun content(
        lessons: List<Lesson>,
        now: LocalDateTime,
        styles: Map<String, SubjectStyle> = emptyMap(),
        notes: Map<String, LessonNote> = emptyMap()
    ): Content? {
        val today = now.toLocalDate()
        val (start, end) = window(lessons, today) ?: return null
        if (now < start || now >= end) return null
        val held = lessons.filter { it.date == today && SubstitutionDisplay.takesPlace(it) }.sortedBy { it.timeFrom }
        fun noteOf(l: Lesson) = notes[LessonNote.key(l)]?.takeIf { NoteReminders.matchesGroups(it, l) }?.text?.takeIf { it.isNotBlank() }
        fun after(l: Lesson) = held.firstOrNull { it.timeFrom >= l.timeTo && it.id != l.id }

        return when (val status = LessonClock.status(held, now)) {
            is LessonClock.During -> {
                val l = status.lesson
                val next = after(l)
                val note = noteOf(l)
                val nextNote = next?.let(::noteOf)
                // Etykieta odliczania (tytuł stoi tuż przy chronometrze): co zacznie się po tej lekcji.
                val title = when {
                    next == null -> "Do końca lekcji"
                    Duration.between(l.timeTo, next.timeFrom).toMinutes() > LessonClock.BREAK_MAX_MINUTES -> "Do okienka"
                    else -> "Do przerwy"
                }
                val lines = buildList {
                    add("Teraz: ${describe(l, styles)}, do ${l.timeTo}")
                    movedLine(l)?.let(::add)
                    substitutionLine(l, styles)?.let(::add)
                    SubstitutionDisplay.groupRelease(l)?.let { add(it.label) }
                    note?.let { add("Notatka: ${preview(it)}") }
                    add(next?.let { "Potem: ${describe(it, styles)}" } ?: "To ostatnia lekcja dzisiaj")
                    next?.let { substitutionLine(it, styles, "Potem zastępstwo") }?.let(::add)
                    next?.let(SubstitutionDisplay::groupRelease)?.let { add("Potem: ${it.label}") }
                    nextNote?.let { add("Notatka do następnej: ${preview(it)}") }
                }
                Content(
                    phase = Phase.LESSON,
                    title = title,
                    countdownTo = today.atTime(l.timeTo),
                    progressFrom = today.atTime(l.timeFrom),
                    text = "Teraz: ${l.number}. ${headline(l, styles)}" + if (note != null || nextNote != null) " · ✎" else "",
                    lines = lines,
                    target = LessonTarget(today, l.number),
                    hasNote = note != null || nextNote != null,
                    windowEnd = end
                )
            }
            is LessonClock.Break -> upcoming(Phase.BREAK, "Przerwa, potem", status.next, today.atTime(status.from), styles, ::noteOf, ::after, end)
            is LessonClock.Before -> {
                val next = status.next.takeIf { it.date == today } ?: return null
                val first = held.first().id == next.id
                if (first) upcoming(Phase.BEFORE, "Pierwsza lekcja", next,
                    today.atTime(next.timeFrom).minusMinutes(LEAD_MINUTES), styles, ::noteOf, ::after, end)
                else {
                    val prevEnd = held.filter { it.timeTo <= now.toLocalTime() }.maxOf { it.timeTo }
                    upcoming(Phase.GAP, "Okienko, potem", next, today.atTime(prevEnd), styles, ::noteOf, ::after, end)
                }
            }
            LessonClock.Nothing -> null
        }
    }

    /**
     * Przed lekcją [next] (przerwa, okienko, przed pierwszą): tytuł "Do lekcji" przy chronometrze
     * odliczającym do jej początku; treść - [what] i ta lekcja z salą (np. "Przerwa, potem: 7. j.niemiecki · s. 104").
     */
    private fun upcoming(
        phase: Phase, what: String, next: Lesson, from: LocalDateTime,
        styles: Map<String, SubjectStyle>, noteOf: (Lesson) -> String?, after: (Lesson) -> Lesson?, end: LocalDateTime
    ): Content {
        val note = noteOf(next)
        val later = after(next)
        val lines = buildList {
            add("$what: ${describe(next, styles)}, od ${next.timeFrom}")
            movedLine(next)?.let(::add)
            substitutionLine(next, styles)?.let(::add)
            SubstitutionDisplay.groupRelease(next)?.let { add(it.label) }
            note?.let { add("Notatka: ${preview(it)}") }
            later?.let { add("Później: ${describe(it, styles)}") }
        }
        return Content(
            phase = phase,
            title = "Do lekcji",
            countdownTo = next.date.atTime(next.timeFrom),
            progressFrom = from,
            text = "$what: ${short(next, styles)}" + if (note != null) " · ✎" else "",
            lines = lines,
            target = LessonTarget(next.date, next.number),
            hasNote = note != null,
            windowEnd = end
        )
    }

    /**
     * Mały napis: koniec lekcji całego dnia i ile jeszcze, np. "Lekcje do 14:25 · 2 h 10 min" (minuty w górę,
     * jak w LessonClock). Przy ostatniej lekcji - tylko godzina końca. Krótko, bo w zwiniętym powiadomieniu
     * dzieli wiersz z tytułem i odliczaniem (dawniej "Koniec lekcji o 14:25 · jeszcze …" ucinało się).
     */
    fun dayLeft(content: Content, now: LocalDateTime): String {
        val end = content.windowEnd
        val minutes = LessonClock.minutesCeil(now.toLocalTime(), end.toLocalTime()).takeIf { now.toLocalDate() == end.toLocalDate() } ?: 0
        val left = if (minutes <= 0) null else SchoolDayEnd.format(minutes)
        return "Lekcje do ${end.toLocalTime()}" + (left?.takeIf { content.countdownTo != end }?.let { " · $it" } ?: "")
    }

    /** Pełne minuty do [Content.countdownTo], w górę (12:30 zostało = 13), najmniej 1. */
    fun minutesLeft(content: Content, now: LocalDateTime): Long {
        val seconds = Duration.between(now, content.countdownTo).seconds.coerceAtLeast(0)
        return ((seconds + 59) / 60).coerceAtLeast(1)
    }

    /**
     * Krótki tekst czasu do kapsuły na pasku stanu (Live Update), np. "12 min"; od 100 min - "2 h".
     * Nakładki producentów (np. realme, OPPO) nie pokazują tam chronometru powiadomienia.
     */
    fun shortCountdown(content: Content, now: LocalDateTime): String {
        val minutes = minutesLeft(content, now)
        return if (minutes < 100) "$minutes min" else "${(minutes + 30) / 60} h"
    }

    /** Kiedy [minutesLeft] spadnie o jeden - wtedy odświeżyć krótki tekst i pasek postępu. */
    fun nextMinuteTick(content: Content, now: LocalDateTime): LocalDateTime =
        content.countdownTo.minusMinutes(minutesLeft(content, now) - 1).let { if (it.isAfter(now)) it else now.plusMinutes(1) }

    /** Krótko do zwiniętej treści: "8. wf · s. Hala3". */
    private fun short(l: Lesson, styles: Map<String, SubjectStyle>): String = "${l.number}. ${headline(l, styles)}"

    /**
     * Najbliższa chwila po [now], w której treść się zmienia: początek okna, początek i koniec każdej
     * lekcji, która się odbywa (koniec ostatniej = koniec okna). Także w kolejnych dniach z [lessons].
     */
    fun nextChange(lessons: List<Lesson>, now: LocalDateTime): LocalDateTime? =
        lessons.filter(SubstitutionDisplay::takesPlace).groupBy { it.date }.flatMap { (date, day) ->
            val (start, _) = window(day, date) ?: return@flatMap emptyList()
            listOf(start) + day.flatMap { listOf(date.atTime(it.timeFrom), date.atTime(it.timeTo)) }
        }.filter { it > now }.minOrNull()

    /** "Matematyka · s. 105" (przy zastępstwie sala albo informacja szkoły: "Fizyka · Zajęcia Świetlicowe"); po zwolnieniu części grup także "Grupa 1 nie ma zajęć". */
    private fun headline(lesson: Lesson, styles: Map<String, SubjectStyle>): String {
        val l = shown(lesson)
        // Sala z zastępstwa jednej grupy nie jest salą dla wszystkich - wtedy "Grupa 2: J. Nowak · s. 211".
        val where = groupChanges(lesson).ifEmpty { listOfNotNull(place(l)) }
        return (listOf(subject(l, styles)) + where + listOfNotNull(SubstitutionDisplay.groupRelease(lesson)?.label)).joinToString(" · ")
    }

    /** Po zwolnieniu części grup - zajęcia pozostałych ([SubstitutionDisplay.groupRelease]). */
    private fun released(l: Lesson): Lesson = SubstitutionDisplay.groupRelease(l)?.lesson ?: l

    /** Zajęcia, o których mówi treść: bez zwolnionych grup, a przy zastępstwie tylko jednej z kilku grup - według planu. */
    private fun shown(l: Lesson): Lesson = released(l).let { SubstitutionDisplay.groupSubstitution(it)?.lesson ?: it }

    private fun groupChanges(l: Lesson): List<String> = SubstitutionDisplay.groupSubstitution(released(l))?.changes.orEmpty()

    /**
     * "4. Fizyka · s. 12 · J. Kowalski"; przy zastępstwie najpierw zastępca (albo informacja szkoły),
     * potem sala - jak wszędzie poza widokiem Dzień.
     */
    private fun describe(lesson: Lesson, styles: Map<String, SubjectStyle>, withSubject: Boolean = true): String {
        val l = shown(lesson)
        val sub = l.substitution
        val who = if (sub != null) sub.substituteTeacher?.trim()?.takeIf { it.isNotEmpty() } ?: SubstitutionDisplay.info(sub)
            else JointGroups.teachers(l)
        val where = place(l)?.takeIf { it != who }
        val parts = listOfNotNull(if (withSubject) "${l.number}. ${subject(l, styles)}" else null,
            *(if (sub != null) arrayOf(who, where) else arrayOf(where, who)))
        return parts.joinToString(" · ")
    }

    /** Lekcja, która się odbywa: przy zastępstwie z lekcją w uwagach ("edukacja zdrowotna") ta lekcja - jak na stronie głównej i w widżecie. */
    private fun subject(l: Lesson, styles: Map<String, SubjectStyle>): String =
        l.substitution?.let(SubstitutionDisplay::lesson) ?: plannedSubject(l, styles)

    private fun plannedSubject(l: Lesson, styles: Map<String, SubjectStyle>): String =
        l.groups.mapNotNull { SubjectStyles.displayName(it.subject, styles) }.distinct().joinToString(" / ")
            .ifBlank { l.note ?: "Lekcja" }

    /** Gdzie są zajęcia: przy zastępstwie nowa sala albo informacja szkoły ("Zajęcia Świetlicowe"), nie sala z planu - jak na Starcie i w widżecie. */
    private fun place(l: Lesson): String? = l.substitution?.let(SubstitutionDisplay::where)
        ?: l.groups.mapNotNull { it.room }.distinct().joinToString(", ").ifBlank { null }?.let(Rooms::label)

    /** "Przeniesiona z 8. lekcji" ([MovedLessons]). */
    private fun movedLine(l: Lesson): String? = l.note.takeIf { l.moved != null }

    /** "Zastępstwo: J. Nowak · s. 211 · za ostatnią lekcję" - nauczyciel pierwszy, potem sala albo informacja. */
    private fun substitutionLine(lesson: Lesson, styles: Map<String, SubjectStyle>, prefix: String = "Zastępstwo"): String? {
        groupChanges(lesson).takeIf { it.isNotEmpty() }?.let { return "$prefix · " + it.joinToString(" · ") }
        val l = shown(lesson)
        val sub = l.substitution ?: return null
        // Lekcja, zastępca i sala są już w linii "Teraz"/"Potem" - tu tylko, za co i za kogo (jak "Za:" na stronie głównej).
        if (SubstitutionDisplay.lesson(sub) != null) {
            val forWhom = listOfNotNull(plannedSubject(l, styles).takeIf { l.groups.isNotEmpty() },
                TeacherNames.display(sub.originalTeacher).takeIf { it.isNotEmpty() }, SubstitutionDisplay.notes(sub))
            return if (forWhom.isEmpty()) null else "$prefix za: " + forWhom.joinToString(" · ")
        }
        val parts = listOfNotNull(SubstitutionDisplay.headline(sub), SubstitutionDisplay.place(sub), SubstitutionDisplay.notes(sub))
        return "$prefix: " + parts.joinToString(" · ")
    }

    private val SPACES = Regex("\\s+")

    private fun preview(text: String): String {
        val oneLine = text.replace(SPACES, " ").trim()
        return if (oneLine.length <= NOTE_PREVIEW) oneLine else oneLine.take(NOTE_PREVIEW - 1).trimEnd() + "…"
    }
}
