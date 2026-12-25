package pl.zse.bydgoszcz.elektron.widget

import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import android.util.Log
import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminders

import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.JointGroups
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import java.time.Duration
import pl.zse.bydgoszcz.elektron.domain.model.ClassNames
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionRelevance
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.repository.observeClassShort
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Objects
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitPreferencesRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitSchoolDay
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.domain.model.SchoolDayEnd
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.util.LogOnChange
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Dostęp do repozytoriów z widżetów (Glance nie wspiera wstrzykiwania przez konstruktor). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun settings(): SettingsRepository
    fun timetable(): TimetableRepository
    fun substitutions(): SubstitutionsRepository
    fun widgetUpdater(): WidgetUpdater
    fun lessonNotes(): LessonNotesRepository
    fun syncCoordinator(): SyncCoordinator
    fun transitPreferences(): TransitPreferencesRepository
    fun transitJourneys(): TransitJourneyRepository
    fun transitSchoolDay(): TransitSchoolDay
    fun transitWidgetRefresher(): TransitWidgetRefresher
}

/** Lekcja przygotowana do wyświetlenia w widżecie. */
data class WidgetLesson(
    val number: Int,
    val title: String,
    val detail: String?,
    val room: String?,
    val timeFrom: LocalTime,
    val timeTo: LocalTime,
    val isSubstitution: Boolean,
    /** Zastępstwo: informacja zamiast sali i uwagi ze strony ("za ostatnią lekcję"). */
    val note: String? = null,
    /** Własny kolor przedmiotu (ARGB) z Ustawień -> Przedmioty; null = akcent. */
    val color: Long? = null,
    val userNote: String? = null,
    val originalSubject: String? = null
) {
    val timeRange: String get() = DateTexts.hours(timeFrom, timeTo)
    val changeDetail: String? get() = detail?.takeIf { isSubstitution }

    fun dayPlanMeta(remaining: String?): String =
        listOfNotNull(remaining ?: timeRange, room?.let { Rooms.label(it) }, changeDetail).joinToString(" · ")
}

/** Zastępstwo przygotowane do widżetu. */
data class WidgetSubstitution(
    /** Dzień i numer lekcji - dotknięcie wiersza otwiera tę lekcję w planie. */
    val target: LessonTarget,
    val dayLabel: String,
    val lessonNumber: Int,
    val title: String,
    val detail: String,
    val note: String? = null,
    val userNote: String? = null
)

sealed interface SubsWidgetState {
    data object NoClass : SubsWidgetState
    data object Failed : SubsWidgetState
    data class Ready(val className: String?, val items: List<WidgetSubstitution>, val refreshAt: LocalDateTime? = null, val readError: Boolean = false,
        /** "Sprawdzono wczoraj, 21:40", gdy dane zastępstw nie są świeże (null - aktualne). */
        val checked: String? = null, val hasData: Boolean = true) : SubsWidgetState
}

sealed interface WidgetState {
    /** Nie wybrano klasy — widżet zaprasza do otwarcia aplikacji. */
    data object NoClass : WidgetState
    data object Failed : WidgetState

    /** Brak lekcji w najbliższych trzech tygodniach: wakacje albo ([noPlan]) w telefonie nie ma jeszcze planu. */
    data class NoLessons(val className: String?, val noPlan: Boolean = false) : WidgetState {
        /** Bez planu nie wiadomo, czy są lekcje - dawniej "Brak lekcji", także w dzień nauki na nowym telefonie bez sieci. */
        val message: String get() = if (noPlan) "Brak zapisanego planu. Otwórz aplikację, żeby go pobrać." else "Brak lekcji w najbliższych dniach."
    }

    data class Ready(
        val className: String?,
        /** "Dziś", "Jutro" albo nazwa dnia tygodnia. */
        val dayLabel: String,
        /** Data pokazywanego dnia (cel dotknięcia lekcji - także gdy to jutro). */
        val date: LocalDate,
        /** Wszystkie lekcje wyświetlanego dnia (po filtrze grup). */
        val lessons: List<WidgetLesson>,
        /** Indeks lekcji trwającej lub najbliższej w [lessons]. */
        val focusIndex: Int,
        /** true = lekcja [focusIndex] właśnie trwa. */
        val focusIsNow: Boolean,
        /** true = wyświetlany dzień to dziś (minione lekcje można przygaszać). */
        val isToday: Boolean,
        /** Trwa przerwa: koniec poprzedniej lekcji (do paska postępu przerwy), inaczej null. */
        val breakFrom: LocalTime?,
        /** Kiedy stan widżetu się zmieni (dzwonek / północ). */
        val nextChangeAt: LocalDateTime,
        /**
         * Kiedy odświeżyć widżet: przy zmianie stanu, a w trakcie lekcji, przerwy i 30 min przed
         * lekcją co minutę (pasek postępu i "Zostało X min" pozostają aktualne).
         */
        val refreshAt: LocalDateTime,
        val readError: Boolean = false,
        /**
         * Pierwsza lekcja, która się jeszcze nie skończyła (dziś; inny dzień - 0). Plan dnia chowa
         * lekcje przed nią jako "za Tobą". Zwolniona lekcja, która dopiero będzie, zostaje widoczna
         * (z informacją szkoły), choć [focusIndex] ją pomija.
         */
        val firstNotPastIndex: Int = 0,
        /**
         * Lekcja po [focus], która się odbywa (zwolnione pomijane, jak w LessonClock); null - brak.
         * Dawniej po prostu następny wiersz, także zwolniony.
         */
        val followingIndex: Int? = null,
        /** Do końca lekcji dzisiaj (gdy włączone w Ustawieniach): koniec ostatniej lekcji, która się odbywa. */
        val dayEnd: LocalTime? = null
    ) : WidgetState {
        val focus: WidgetLesson get() = lessons[focusIndex]
        val following: WidgetLesson? get() = followingIndex?.let(lessons::getOrNull)
    }
}

/** Cele dotknięcia w widżetach planu (czysta logika, testowalna). */
object WidgetTargets {
    /** Lekcja [index] ze stanu [state] (data pokazywanego dnia + numer); null bez lekcji. */
    fun lesson(state: WidgetState, index: Int): LessonTarget? {
        val ready = state as? WidgetState.Ready ?: return null
        val lesson = ready.lessons.getOrNull(index) ?: return null
        return LessonTarget(ready.date, lesson.number)
    }

    /** Lekcja pokazywana w widżecie Następna lekcja (trwająca albo najbliższa). */
    fun focus(state: WidgetState): LessonTarget? =
        (state as? WidgetState.Ready)?.let { lesson(it, it.focusIndex) }
}

object WidgetDataLoader {

    private val subsLog = LogOnChange()

    fun entryPoint(context: Context): WidgetEntryPoint =
        EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

    /** Kolory widżetów według ustawień aplikacji (motyw, kolory z tapety). */
    suspend fun palette(context: Context): WidgetPalette {
        val ep = entryPoint(context)
        val mode = runCatchingCancellable { ep.settings().themeMode.first() }.getOrDefault(ThemeMode.SYSTEM)
        val dynamic = runCatchingCancellable { ep.settings().dynamicColor.first() }.getOrDefault(false)
        val opacity = runCatchingCancellable { ep.settings().widgetLook.first().opacity }.getOrDefault(100)
        val accent = runCatchingCancellable { ep.settings().accent.first() }.getOrDefault(AccentSetting())
        val look = runCatchingCancellable { ep.settings().look.first() }.getOrDefault(LookSetting())
        // Odczyt kolorów tapety to wywołanie usługi systemowej - poza wątkiem głównym i z limitem czasu.
        val wallpaper = if (mode == ThemeMode.SYSTEM && opacity < WidgetWallpaper.OPACITY)
            withTimeoutOrNull(1_000) {
                withContext(Dispatchers.IO) { WidgetWallpaper.supportsDarkText(context) }
            } else null
        return WidgetPalettes.create(context, WidgetWallpaper.effectiveMode(mode, opacity, wallpaper), dynamic, opacity, accent, look)
    }

    suspend fun load(context: Context): WidgetState = runCatchingCancellable { loadChecked(context) }
        .onFailure { Log.w("WidgetData", "Nie udało się odczytać danych", it) }
        .getOrDefault(WidgetState.Failed)

    private suspend fun loadChecked(context: Context): WidgetState {
        val ep = entryPoint(context)
        val classId = ep.settings().selectedClassId.first() ?: return WidgetState.NoClass
        val groups = ep.settings().groupSelections(classId).first()
        val nowDt = AppClock.now()
        val today = nowDt.toLocalDate()
        val lessons = LessonGroups.filter(ep.timetable().getLessonsOnce(classId, today, today.plusDays(SchoolCalendar.LOOKAHEAD_DAYS)), groups)
        val styles = runCatchingCancellable { ep.settings().subjectStyles.first() }.getOrDefault(emptyMap())
        val look = runCatchingCancellable { ep.settings().widgetLook.first() }.getOrDefault(WidgetLook())
        val notes = runCatchingCancellable { ep.lessonNotes().notes.first() }.getOrDefault(emptyList())
        val dayEnd = runCatchingCancellable { ep.settings().showDayEnd.first() }.getOrDefault(false)
        val teachers = ep.settings().teacherAliases.first()
        return buildState(teachers.lessons(lessons), nowDt, styles, look, notes, dayEnd)
    }

    /**
     * Czysta logika stanu widżetu (bez bazy i Androida — testowalna): który dzień pokazać,
     * trwająca/najbliższa lekcja, przerwa, kiedy stan się zmieni i kiedy odświeżyć.
     * Jeden odczyt czasu ([nowDt]) — dawniej data i godzina były pobierane osobno.
     * [lessons] muszą być już po filtrze grup.
     */
    internal fun buildState(
        lessons: List<Lesson>,
        nowDt: LocalDateTime,
        styles: Map<String, SubjectStyle> = emptyMap(),
        look: WidgetLook = WidgetLook(),
        notes: List<LessonNote> = emptyList(),
        showDayEnd: Boolean = false
    ): WidgetState {
        val today = nowDt.toLocalDate()
        val now = nowDt.toLocalTime()
        val className = lessons.firstOrNull()?.className

        // Dzień do pokazania: dziś, jeśli zostały jeszcze lekcje; inaczej najbliższy dzień z lekcjami.
        // Lekcje, z których klasa jest zwolniona ("Uczniowie zwolnieni do domu", "przychodzą później"),
        // nie są "trwającą" ani "następną" lekcją - jak w planie, przypomnieniach i ekranie startowym.
        // Zostają na liście Planu dnia, żeby było widać informację szkoły.
        val takesPlace = SubstitutionDisplay::takesPlace
        val byDay = lessons.groupBy { it.date }.toSortedMap()
        val todayRemaining = byDay[today].orEmpty().any { takesPlace(it) && it.timeTo > now }
        val day = if (todayRemaining) today else byDay.entries.firstOrNull { (d, l) -> d > today && l.any(takesPlace) }?.key
            ?: return WidgetState.NoLessons(className, noPlan = className == null && SchoolCalendar.schoolSoon(today))

        val dayLessons = byDay.getValue(day).filterNot { it.hidden }.sortedBy { it.number }
        val notesByKey = notes.associateBy { it.key }
        val isToday = day == today
        val focusIndex = dayLessons.indexOfFirst { takesPlace(it) && (!isToday || it.timeTo > now) }.coerceAtLeast(0)
        val focusLesson = dayLessons[focusIndex]
        val focusIsNow = isToday && now >= focusLesson.timeFrom

        val nextChangeAt = when {
            !isToday -> today.plusDays(1).atTime(0, 1)           // "Jutro" -> "Dziś" o północy
            focusIsNow -> day.atTime(focusLesson.timeTo)          // koniec trwającej lekcji
            else -> day.atTime(focusLesson.timeFrom)              // początek najbliższej
        }

        // Co minutę tylko wtedy, gdy widżet pokazuje coś zmieniającego się z minuty na minutę:
        // trwająca lekcja / przerwa (pasek, "Zostało X min") i ostatnie 30 min przed lekcją ("Za X min").
        // Alarm bez budzenia telefonu (WidgetUpdater): przy wygaszonym ekranie nic się nie dzieje, a po jego
        // włączeniu widżet ma ten sam czas co strona główna. Dawniej co 5 min - "Zostało" i pasek
        // rozjeżdżały się nawet o 4 min z powiadomieniem na żywo.
        // Przerwa tylko przy krótkiej luce (LessonClock) - okienko to nie przerwa.
        val previous = dayLessons.subList(0, focusIndex).lastOrNull(takesPlace)
        val breakFrom = if (isToday && !focusIsNow && previous != null)
            previous.timeTo.takeIf {
                it <= now && Duration.between(it, focusLesson.timeFrom).toMinutes() <= LessonClock.BREAK_MAX_MINUTES
            } else null
        val countdownFrom = day.atTime(focusLesson.timeFrom).minusMinutes(LessonClock.COUNTDOWN_MINUTES)
        val dayEnd = if (showDayEnd) SchoolDayEnd.of(lessons, nowDt)?.end else null
        val refreshAt = when {
            focusIsNow || breakFrom != null -> minOf(nextChangeAt, nextFullMinute(nowDt))
            isToday && nowDt >= countdownFrom -> minOf(nextChangeAt, nextFullMinute(nowDt))
            // "Do końca lekcji" zmienia się co minutę przez cały dzień lekcji, także w okienku.
            dayEnd != null -> minOf(nextChangeAt, nextFullMinute(nowDt))
            isToday -> minOf(nextChangeAt, countdownFrom)
            else -> nextChangeAt
        }

        return WidgetState.Ready(
            className = className,
            dayLabel = dayLabel(day, today),
            date = day,
            lessons = dayLessons.map { toWidgetLesson(it, styles, look).copy(userNote = userNote(it, notesByKey)) },
            focusIndex = focusIndex,
            focusIsNow = focusIsNow,
            isToday = isToday,
            breakFrom = breakFrom,
            nextChangeAt = nextChangeAt,
            refreshAt = refreshAt,
            firstNotPastIndex = if (isToday) dayLessons.indexOfFirst { it.timeTo > now }.let { if (it < 0) focusIndex else minOf(it, focusIndex) } else 0,
            followingIndex = (focusIndex + 1 until dayLessons.size).firstOrNull { takesPlace(dayLessons[it]) },
            dayEnd = dayEnd
        )
    }

    /**
     * Nadchodzące zastępstwa dla klasy i grup użytkownika (do widżetu "Zastępstwa").
     * Dzisiejsze po zakończeniu lekcji znikają, jak w aplikacji.
     */
    suspend fun loadSubstitutions(context: Context): SubsWidgetState = runCatchingCancellable { loadSubstitutionsChecked(context) }
        .onFailure { Log.w("WidgetData", "Nie udało się odczytać danych", it) }
        .getOrDefault(SubsWidgetState.Failed)

    private suspend fun loadSubstitutionsChecked(context: Context): SubsWidgetState {
        val ep = entryPoint(context)
        val classId = ep.settings().selectedClassId.first() ?: return SubsWidgetState.NoClass
        val short = ep.timetable().observeClassShort(classId, ep.settings()).first() ?: return SubsWidgetState.Failed
        val groups = ep.settings().groupSelections(classId).first()
        // Jeden odczyt zegara: data i godzina osobno o północy dawały chwilę z wczoraj.
        val nowDt = AppClock.now()
        val today = nowDt.toLocalDate()
        val now = nowDt.toLocalTime()
        val lessons = ep.timetable().getLessonsOnce(classId, today, today.plusDays(14))
        val ends = SubstitutionRelevance.lessonEnds(lessons, today)
        val notesByKey = runCatchingCancellable { ep.lessonNotes().notes.first() }.getOrDefault(emptyList()).associateBy { it.key }
        val shownLessons = LessonGroups.filter(lessons, groups).associateBy { LessonNote.key(it) }
        val teachers = ep.settings().teacherAliases.first()
        val subs = ep.substitutions().getAllFrom(today)
            .asSequence()
            .filter { SubstitutionRelevance.matchesClass(it, short) }
            .filter { LessonGroups.substitutionRelevant(it, lessons, groups) }
            .filterNot { SubstitutionRelevance.isOver(it, nowDt, ends) }   // jak zakładka i strona główna
            .sortedWith(compareBy({ it.date }, { it.lessonNumber }))
            .map(teachers::substitution)
            .map { s ->
                val lesson = shownLessons[LessonNote.key(classId, s.date, s.lessonNumber)]
                // Numer grupy, gdy uczeń widzi też inne grupy tej lekcji (nie wybrał swojej).
                val group = if (lesson == null) s.groupNumber else SubstitutionDisplay.onlyGroup(lesson, s)
                val place = SubstitutionDisplay.place(s) ?: TeacherNames.display(s.originalTeacher).takeIf { it.isNotBlank() }?.let { "Za: $it" }
                WidgetSubstitution(
                    target = LessonTarget(s.date, s.lessonNumber),
                    dayLabel = dayLabel(s.date, today),
                    lessonNumber = s.lessonNumber,
                    title = SubstitutionDisplay.headline(s),
                    detail = listOfNotNull(group?.let { "grupa $it" }, place).joinToString(" · "),
                    note = SubstitutionDisplay.notes(s),
                    userNote = lesson?.let { userNote(it, notesByKey) }
                )
            }.toList()
        // Diagnostyka (raport "Zgłoś problem"): czy widżet miał wiersze i jakie cele.
        val summary = "${subs.size} zastępstw: ${subs.joinToString { "${it.target.date}/${it.target.lessonNumber}" }}"
        if (subsLog.changed(summary)) Log.i("SubstitutionsWidget", "Stan: $summary")
        val lastSuccess = runCatchingCancellable {
            ep.syncCoordinator().observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).first()
        }.getOrNull()?.let { LocalDateTime.ofInstant(it, AppClock.schoolZone) }
        val confirmed = lastSuccess != null && (subs.isNotEmpty() || runCatchingCancellable {
            ep.syncCoordinator().observeSourceError(SyncOutcome.SUBSTITUTIONS).first() == null
        }.getOrDefault(false))
        val freshness = SubstitutionsFreshness.of(lastSuccess, nowDt)
        val refreshAt = listOfNotNull(nextSubstitutionChange(nowDt, subs.map { it.target }, ends), freshness.staleAt).min()
        return SubsWidgetState.Ready(ClassNames.clean(short), subs, refreshAt, checked = freshness.label, hasData = confirmed)
    }

    private fun dayLabel(day: LocalDate, today: LocalDate): String = DateTexts.lessonDay(day, today)

    internal fun userNote(lesson: Lesson, notesByKey: Map<String, LessonNote>): String? =
        notesByKey[LessonNote.key(lesson)]?.takeIf { NoteReminders.matchesGroups(it, lesson) }
            ?.text?.takeIf { it.isNotBlank() }

    private fun toWidgetLesson(l: Lesson, styles: Map<String, SubjectStyle>, look: WidgetLook): WidgetLesson {
        // Zwolniona tylko część grup: zajęcia pozostałych w kolorze zastępstwa i dopisek, kto nie ma lekcji.
        SubstitutionDisplay.groupRelease(l)?.let { release ->
            val shown = toWidgetLesson(release.lesson, styles, look)
            return shown.copy(isSubstitution = true, note = listOfNotNull(release.label, shown.note).joinToString(" · "))
        }
        // Zastępstwo jednej z kilku grup: zajęcia z planu bez sali (każda grupa ma inną) i "Grupa 2: J. Nowak · s. 211".
        SubstitutionDisplay.groupSubstitution(l, look.showTeacher, look.showRoom)?.let { part ->
            return toWidgetLesson(part.lesson, styles, look).copy(isSubstitution = true, detail = null, room = null, note = part.changes.joinToString(" · "))
        }
        val sub = l.substitution
        if (sub != null) {
            val subject = SubjectStyles.displayName(LessonGroups.subjectFor(sub, l.groups), styles)
            val hasSubstitute = !sub.substituteTeacher.isNullOrBlank()
            val info = sub.roomOrInfo.trim()
            val isRoom = hasSubstitute && SubstitutionDisplay.isRoom(info)
            return WidgetLesson(
                number = l.number,
                title = if (hasSubstitute && !look.showTeacher) SubstitutionDisplay.lesson(sub) ?: subject ?: "Zastępstwo"
                    else SubstitutionDisplay.headline(sub),
                originalSubject = subject.takeIf { hasSubstitute && look.showTeacher && SubstitutionDisplay.lesson(sub) == null },
                detail = when {
                    !look.showTeacher -> null
                    SubstitutionDisplay.lesson(sub) != null -> sub.substituteTeacher?.trim()
                    else -> listOfNotNull(subject, TeacherNames.display(sub.originalTeacher).takeIf { it.isNotBlank() })
                        .joinToString(" · ").takeIf { it.isNotBlank() }?.let { "Za: $it" }
                },
                room = info.takeIf { isRoom && look.showRoom },
                timeFrom = l.timeFrom, timeTo = l.timeTo,
                isSubstitution = true,
                note = listOfNotNull(info.takeIf { hasSubstitute && !isRoom && it.isNotEmpty() }, SubstitutionDisplay.notes(sub))
                    .joinToString(" · ").ifBlank { null }
            )
        }
        // Nazwa bez sufiksu grupy ("zaj.prakt-2/3" -> "zaj.prakt") albo własna z Ustawień.
        val title = l.groups.mapNotNull { g -> SubjectStyles.displayName(g.subject, styles) }
            .distinct().joinToString(" / ").ifBlank { l.note ?: "Lekcja" }
        return WidgetLesson(
            number = l.number,
            title = title,
            detail = if (look.showTeacher) JointGroups.teachers(l) else null,
            room = l.groups.mapNotNull { it.room }.distinct().joinToString(", ").ifBlank { null }?.takeIf { look.showRoom },
            timeFrom = l.timeFrom, timeTo = l.timeTo,
            // Przeniesiona z innej godziny - wyróżniona jak zmiana, z dopiskiem skąd.
            isSubstitution = l.moved != null,
            note = l.note.takeIf { l.moved != null },
            color = SubjectStyles.colorOf(l.groups.firstOrNull()?.subject, styles)
        )
    }
}

/**
 * Czas przy lekcji widżetu w chwili [now] - ta sama reguła co strona główna (LessonClock):
 * w trakcie "Zostało X min", w przerwie "Lekcja za X min", przed lekcją "Za X min" dopiero
 * w ostatnich [LessonClock.COUNTDOWN_MINUTES] min (okienko i inny dzień - bez odliczania).
 */
internal fun widgetTimeStatus(state: WidgetState.Ready, now: LocalTime): String? {
    val lesson = state.focus
    return when {
        state.focusIsNow -> "Zostało ${LessonClock.minutesCeil(now, lesson.timeTo)} min"
        state.breakFrom != null -> "Lekcja za ${LessonClock.minutesCeil(now, lesson.timeFrom)} min"
        state.isToday && now <= lesson.timeFrom &&
            LessonClock.minutesCeil(now, lesson.timeFrom) <= LessonClock.COUNTDOWN_MINUTES ->
            "Za ${LessonClock.minutesCeil(now, lesson.timeFrom)} min"
        else -> null
    }
}

/** Krótki opis stanu widżetu planu do diagnostyki ("Dziś, lekcja 3 trwa, Do końca lekcji: …, odświeżenie 10:31"). */
internal fun widgetDiagSummary(state: WidgetState, now: LocalDateTime): String = when (state) {
    is WidgetState.Ready -> listOfNotNull(
        state.dayLabel,
        state.lessons.getOrNull(state.focusIndex)?.let { "lekcja ${it.number}" + if (state.focusIsNow) " trwa" else "" },
        widgetDayEnd(state, now.toLocalTime()),
        "odświeżenie ${state.refreshAt.toLocalTime().withNano(0)}"
    ).joinToString(", ")
    is WidgetState.NoLessons -> if (state.noPlan) "brak planu" else "brak lekcji"
    WidgetState.NoClass -> "brak klasy"
    WidgetState.Failed -> "błąd odczytu"
}

/** "Do końca lekcji: 2 h 10 min · do 14:25" w chwili [now]; null - wyłączone albo po lekcjach. */
internal fun widgetDayEnd(state: WidgetState.Ready, now: LocalTime): String? {
    val end = state.dayEnd ?: return null
    if (!state.isToday || now >= end) return null
    return "Do końca lekcji: ${pl.zse.bydgoszcz.elektron.domain.model.SchoolDayEnd.format(LessonClock.minutesCeil(now, end))} · do $end"
}

/**
 * Nagłówek małego widżetu (bez miejsca na wiersz czasu): czas razem z etykietą, np. "ZA 12 MIN",
 * "TERAZ · 12 MIN", "PRZERWA · 4 MIN". Bez odliczania - sama etykieta ([fallback]).
 */
internal fun widgetCompactLabel(state: WidgetState.Ready, now: LocalTime, fallback: String): String {
    val lesson = state.focus
    return when {
        state.focusIsNow -> "TERAZ · ${LessonClock.minutesCeil(now, lesson.timeTo)} MIN"
        state.breakFrom != null -> "PRZERWA · ${LessonClock.minutesCeil(now, lesson.timeFrom)} MIN"
        widgetTimeStatus(state, now) != null -> "ZA ${LessonClock.minutesCeil(now, lesson.timeFrom)} MIN"
        else -> fallback
    }
}

/** Kolejna lekcja w jednej linii (mały widżet): "Potem: 4. fizyka · 10:45 · s. 12". */
internal fun followingShort(lesson: WidgetLesson): String =
    listOfNotNull("Potem: ${lesson.number}. ${lesson.title}", lesson.timeFrom.toString(),
        lesson.room?.let { Rooms.label(it) } ?: lesson.note).joinToString(" · ")

/** Midnight updates date labels; today's known lesson ends remove completed substitutions. */
internal fun nextSubstitutionChange(now: LocalDateTime, targets: List<LessonTarget>, ends: Map<Int, LocalTime>): LocalDateTime =
    (targets.filter { it.date == now.toLocalDate() }.mapNotNull { target ->
        ends[target.lessonNumber]?.let { now.toLocalDate().atTime(it) }?.takeIf { it > now }
    } + now.toLocalDate().plusDays(1).atStartOfDay()).minOrNull()!!

/** Identyfikator wiersza listy Plan dnia: numer lekcji (8 bitów) i skrót treści - zawsze nieujemny. */
internal fun dayPlanRowId(number: Int, contentHash: Int): Long =
    ((contentHash.toLong() and 0xFFFFFFFFL) shl 8) or (number.toLong() and 0xFFL)

/**
 * Skrót tego, co wiersz Planu dnia pokazuje i otwiera: także etykieta dnia ("jutro" -> "dziś" po północy) i liczba wierszy
 * (od niej zależy miejsce na notatkę) - bez nich launcher zostawiał stary wiersz. [extra] - wygląd zależny od widżetu.
 */
internal fun dayPlanRowHash(state: WidgetState.Ready, lesson: WidgetLesson, visible: Int, now: LocalTime, vararg extra: Any?): Int {
    val highlighted = lesson.number == state.focus.number
    return Objects.hash(state.date, state.dayLabel, visible, lesson, highlighted, state.isToday && lesson.timeTo <= now,
        now.takeIf { state.isToday && highlighted }, extra.asList())
}

/** Zachowaj ostatni odczyt w otwartej sesji, ale nie przedstawiaj go jako świeżych danych. */
internal fun retainWidgetData(previous: WidgetState, fresh: WidgetState): WidgetState =
    if (fresh == WidgetState.Failed && previous is WidgetState.Ready) previous.copy(readError = true) else fresh

internal fun retainSubsWidgetData(previous: SubsWidgetState, fresh: SubsWidgetState): SubsWidgetState =
    if (fresh == SubsWidgetState.Failed && previous is SubsWidgetState.Ready) previous.copy(readError = true) else fresh

/** Odświeżenie widżetów planu w trakcie lekcji, przerwy i odliczania przed lekcją. */
internal const val LIVE_REFRESH_MINUTES = 1L

/**
 * Następna pełna minuta po [now]. "Zostało X min" (zaokrąglone w górę do lekcji o pełnej minucie) zmienia się
 * równo z pełną minutą - dawniej odświeżenie szło "teraz + 1 min" od chwili rysowania, więc widżet narysowany
 * o 10:31:40 zmieniał liczbę dopiero o 10:32:40, prawie minutę po powiadomieniu na żywo.
 */
internal fun nextFullMinute(now: LocalDateTime): LocalDateTime =
    now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(LIVE_REFRESH_MINUTES)

/** Ponowienie odczytu po błędzie - bez tego widżet czekał na 30-minutowe zabezpieczenie systemu albo synchronizację. */
internal const val WIDGET_RETRY_MINUTES = 15L

/** Następne przeładowanie widżetu planu; brak lekcji - tuż po północy (wejście kolejnego dnia w zakres). */
internal fun widgetTickAt(state: WidgetState, now: LocalDateTime): LocalDateTime? = when (state) {
    is WidgetState.Ready -> state.refreshAt
    is WidgetState.NoLessons -> now.toLocalDate().plusDays(1).atTime(0, 1)
    WidgetState.Failed -> now.plusMinutes(WIDGET_RETRY_MINUTES)
    WidgetState.NoClass -> null
}

internal fun subsWidgetTickAt(state: SubsWidgetState, now: LocalDateTime): LocalDateTime? = when (state) {
    is SubsWidgetState.Ready -> state.refreshAt
    SubsWidgetState.Failed -> now.plusMinutes(WIDGET_RETRY_MINUTES)
    SubsWidgetState.NoClass -> null
}

/**
 * Aktualność danych widżetu Zastępstwa. Uśpiona aplikacja (oszczędzanie baterii) albo brak sieci
 * zostawiały "Brak zastępstw" z danych sprzed wielu godzin bez żadnej informacji.
 * Etykieta, gdy ostatnie udane sprawdzenie nie jest z dziś albo ma ponad [STALE_HOURS] h.
 */
internal object SubstitutionsFreshness {
    const val STALE_HOURS = 3L
    data class Result(val label: String?, val staleAt: LocalDateTime?)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE = DateTimeFormatter.ofPattern("dd.MM")

    fun of(lastSuccess: LocalDateTime?, now: LocalDateTime): Result {
        if (lastSuccess == null) return Result("Zastępstw jeszcze nie sprawdzono", null)
        val staleAt = lastSuccess.plusHours(STALE_HOURS)
        val today = now.toLocalDate()
        if (lastSuccess.toLocalDate() == today && now < staleAt) return Result(null, staleAt)
        // Jak "Sprawdzono 12:49" w aplikacji, z "dziś" - napis pojawia się tylko przy danych sprzed kilku godzin.
        val day = when (lastSuccess.toLocalDate()) {
            today -> "dziś"
            today.minusDays(1) -> "wczoraj"
            else -> lastSuccess.format(DATE)
        }
        return Result("Sprawdzono $day, ${lastSuccess.format(TIME)}", null)
    }
}
