package pl.zse.bydgoszcz.elektron.presentation.substitutions

import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import java.time.LocalDateTime
import java.time.LocalTime
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionRelevance
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.repository.observeClassShort
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import pl.zse.bydgoszcz.elektron.presentation.common.visibleMinuteTicker
import java.time.LocalDate
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import android.util.Log
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubstitutionsViewModel @Inject constructor(
    private val repo: SubstitutionsRepository,
    settings: SettingsRepository,
    timetableRepo: TimetableRepository,
    private val coordinator: SyncCoordinator,
    private val notifications: NotificationsRepository
) : ViewModel() {
    private val visible = MutableStateFlow(false)
    fun setVisible(value: Boolean) { visible.value = value }

    /** Aplikacja na pierwszym planie (STARTED) - tylko wtedy zakładkę naprawdę widać. */
    private val started = MutableStateFlow(false)
    fun setStarted(value: Boolean) { started.value = value }


    val refreshMessage = MutableStateFlow<String?>(null)
    val lastError = coordinator.observeSourceError(SyncOutcome.SUBSTITUTIONS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val lastSuccess = coordinator.observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val wasLoaded = coordinator.observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Trwa pierwsza synchronizacja albo odświeżanie — pusta lista to wtedy "ładowanie", nie "brak". */
    val isLoading: StateFlow<Boolean> = combine(coordinator.initialSyncPending, _isRefreshing) { p, r -> p || r }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Pull-to-refresh: pobiera świeże zastępstwa ze strony szkoły. */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            try {
                // Przez koordynator: komunikat błędu, przypomnienia, widżety, powiadomienia - tam.
                val outcome = coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
                if (!outcome.interrupted) refreshMessage.value = SyncOutcome.errorMessage(outcome.failures)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { refreshMessage.value = SyncErrors.userMessage(e) }
            finally {
                _isRefreshing.value = false
            }
        }
    }

    /** [label]: "Dziś · 28 września" — liczone tu, żeby po północy zmieniło się samo. */
    data class DayGroup(val date: LocalDate, val label: String, val items: List<Substitution>,
        /** Informacja szkoły pod datą na stronie zastępstw; dzień z samą informacją też jest na liście. */
        val notice: SchoolNotice? = null,
        /** Ile zastępstw tego dnia już minęło (schowane, są w planie) - dzień z samą informacją szkoły nie pisze wtedy "Brak zastępstw". */
        val passed: Int = 0,
        /** Ile nadchodzących zastępstw tego dnia dotyczy innych grup klasy. */
        val otherGroups: Int = 0,
        /** Zastępstwa bez przypisanej klasy (zajęcia łączone) - szkoła nie podała klasy, mogą dotyczyć ucznia. */
        val unassigned: List<Substitution> = emptyList(),
        /** Identyfikatory wpisów bez klasy, które pasują nauczycielem i numerem do lekcji ucznia ("Możliwe zastępstwo"). */
        val possible: Set<String> = emptySet()) {
        /** Tekst karty dnia bez widocznych zastępstw (dzień jest na liście dzięki informacji szkoły). */
        val emptyText: String get() = emptyDayText(passed, otherGroups)
    }

    /** Lista + czy schowano dzisiejsze zastępstwa (lekcje już się skończyły). */
    private data class Content(
        val days: List<DayGroup>,
        val todayHidden: Boolean,
        val ready: Boolean = true,
        /** Bez skrótu klasy nie wiadomo, które zastępstwa są jej - to nie "Brak zastępstw". */
        val classKnown: Boolean = true,
        /** Zastępstwa klasy dla grup, do których użytkownik nie należy (nie minione). */
        val otherGroups: List<Substitution> = emptyList()
    )

    private val classIdFlow = settings.selectedClassId
    // Bieżąca data (przebudowywana po północy) — ViewModel żyje przez cały czas działania appki.
    private val startDay = currentDateFlow()

    private val classShortFlow = classIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(null) else timetableRepo.observeClassShort(cid, settings)
    }

    private val lessonsFlow = combine(classIdFlow, startDay) { cid, day -> cid to day }.flatMapLatest { (cid, day) ->
        if (cid == null) flowOf(emptyList())
        // Zakres ~miesiąca: lekcje potrzebne też do oceny, czy zastępstwo dla konkretnej
        // grupy (np. "2D(1)") dotyczy grupy użytkownika — nie tylko do ucinania dzisiejszych.
        else timetableRepo.observeLessons(cid, day, day.plusDays(30))
    }

    // Optymalizacja: dawniej observeFrom(2000-01-01) — cała 60-dniowa historia była
    // czytana z bazy przy każdej zmianie, a potem i tak odrzucana (sub.date < today).
    // Ticker przelicza listę co 30 s, żeby zakończone dziś lekcje znikały na bieżąco.
    private val content: StateFlow<Content> = combine(
        classShortFlow,
        startDay.flatMapLatest { day -> combine(repo.observeFrom(day), repo.observeNotices(day)) { subs, notices -> subs to notices } },
        lessonsFlow,
        settings.activeGroupSelections,
        visibleMinuteTicker(visible)
    ) { short, (subs, notices), lessons, groups, _ ->
        if (short == null) return@combine Content(emptyList(), false, classKnown = false)
        val now = AppClock.now()
        val today = now.toLocalDate()
        // Zastępstwo znika z zakładki po końcu SWOJEJ lekcji (dzwonki z planu klasy, także lekcje
        // innych grup) - w planie lekcji zostaje. Dawniej dopiero po wszystkich lekcjach dnia.
        val ends = SubstitutionRelevance.lessonEnds(lessons, today)
        val (relevant, otherGroups) = subs.filter { SubstitutionRelevance.matchesClass(it, short) }
            .filter { sub -> sub.date >= today }
            .map { LessonGroups.withSubject(it, lessons, groups) }   // "Za: przedmiot · nauczyciel"
            .partition { LessonGroups.substitutionRelevant(it, lessons, groups) }
        val (over, shown) = relevant.partition { SubstitutionRelevance.isOver(it, now, ends) }
        val others = otherGroups.filterNot { SubstitutionRelevance.isOver(it, now, ends) }
            .sortedWith(compareBy({ it.date }, { it.lessonNumber }))
        val passedByDay = over.groupingBy { it.date }.eachCount()
        // Wpisy bez klasy pasujące do lekcji ucznia (dzień, numer, nauczyciel grupy) - jak "Możliwe zastępstwo" w planie.
        val possible = LessonGroups.filter(lessons, groups).flatMap { it.possibleSubstitutions }.mapTo(HashSet()) { it.id }
        // Bez klasy: do końca swojej lekcji (dzwonki z planu klasy), jak zastępstwa klasy. Bez wpisów, które szkoła
        // przypisała w uwagach innym klasom, i bez tych, które klasa ucznia ma już jako kopię z uwag.
        val unassignedByDay = SubstitutionRelevance.unassignedShown(subs, relevant, possible)
            .filter { it.date >= today }
            .filterNot { SubstitutionRelevance.isOver(it, now, ends) }
            .groupBy { it.date }
        val othersByDay = others.groupingBy { it.date }.eachCount()
        Content(
            days = shown.groupBy { it.date }.toSortedMap().let { byDay ->
                (byDay.keys + unassignedByDay.keys + notices.filter { (d, n) -> d >= today && n.hasContent }.keys).toSortedSet().map { d ->
                    DayGroup(d, dayLabel(d, today), byDay[d].orEmpty().sortedWith(compareBy({ it.lessonNumber })), notices[d],
                        passed = passedByDay[d] ?: 0, otherGroups = othersByDay[d] ?: 0,
                        unassigned = unassignedByDay[d].orEmpty().sortedWith(compareBy({ it.id !in possible }, { it.lessonNumber }, { it.originalTeacher })),
                        possible = unassignedByDay[d].orEmpty().mapTo(HashSet()) { it.id }.intersect(possible))
                }
            },
            todayHidden = over.any { it.date == today },
            otherGroups = others
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Content(emptyList(), false, ready = false))

    /**
     * Obejrzane przy poprzednim otwarciu zakładki - punkt odniesienia znaczników "Nowe" i "Zmienione"
     * (null - bez znaczników). Odświeżany przy każdym wejściu na zakładkę, nie przy powrocie aplikacji z tła:
     * znaczniki zostają, gdy uczeń na chwilę przełączy się na inną aplikację.
     */
    private val viewedBefore = MutableStateFlow<Set<String>?>(null)

    init {
        viewModelScope.launch {
            var baselineLoaded = false
            var hiddenAtNs = 0L
            visible.collectLatest { shown ->
                if (!shown) { hiddenAtNs = System.nanoTime(); return@collectLatest }
                // Obrót ekranu, zmiana motywu albo czcionki odtwarzają ekran: na ułamek sekundy jest "niewidoczny".
                // Nowy punkt odniesienia dopiero po prawdziwym wyjściu z zakładki, inaczej plakietki znikałyby przy obrocie.
                if (!baselineLoaded || System.nanoTime() - hiddenAtNs > REVISIT_AFTER_NS) {
                    viewedBefore.value = notifications.getViewedSubstitutions()
                    baselineLoaded = true
                }
                // Zapis obejrzanych tylko na pierwszym planie: zastępstwo pobrane w tle (aplikacja schowana
                // na tej zakładce, potem zamknięta przez system) nie może zniknąć ze znaczników niewidziane.
                combine(started, startDay.flatMapLatest { repo.observeFrom(it) }) { fg, subs -> subs.takeIf { fg } }
                    .filterNotNull()
                    .map { subs -> subs.mapTo(HashSet(), SubstitutionChanges::key) }
                    .distinctUntilChanged()
                    .collect { keys ->
                        runCatchingCancellable { notifications.setViewedSubstitutions(keys) }
                            .onFailure { Log.w(TAG, "Nie udało się zapisać obejrzanych zastępstw", it) }
                    }
            }
        }
    }

    /** ID zastępstwa -> "Nowe"/"Zmienione" względem poprzedniego otwarcia zakładki. */
    val marks: StateFlow<Map<String, SubstitutionChanges.Mark>> = combine(viewedBefore, content) { viewed, c ->
        SubstitutionChanges.marks(c.days.flatMap { it.items + it.unassigned } + c.otherGroups, viewed)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val days: StateFlow<List<DayGroup>> = content.map { it.days }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Zastępstwa innych grup klasy - ukryte, ale do pokazania na żądanie ("Pokaż zastępstwa
     * innych grup"), żeby nie wyglądało, że aplikacja coś zgubiła (bot na Discordzie grup nie zna).
     */
    val otherGroups: StateFlow<List<Substitution>> = content.map { it.otherGroups }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _showOtherGroups = MutableStateFlow(false)
    val showOtherGroups: StateFlow<Boolean> = _showOtherGroups

    fun toggleOtherGroups() {
        _showOtherGroups.value = !_showOtherGroups.value
    }

    /** Pierwsze dane już są - do tego czasu lista niewidoczna (bez mignięcia "Brak zastępstw"). */
    val ready: StateFlow<Boolean> = content.map { it.ready }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val classKnown: StateFlow<Boolean> = content.map { it.classKnown }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Dzisiejsze zastępstwa schowane po ich lekcjach - ekran mówi, gdzie ich szukać. */
    val todayHidden: StateFlow<Boolean> = content.map { it.todayHidden }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
}

private const val TAG = "SubstitutionsVM"
private const val REVISIT_AFTER_NS = 2_000_000_000L
private val PL = Locale.forLanguageTag("pl-PL")
private val DAY_FMT = DateTimeFormatter.ofPattern("d MMMM", PL)

internal fun dayLabel(date: LocalDate, today: LocalDate): String {
    val prefix = when (date) {
        today -> "Dziś"
        today.plusDays(1) -> "Jutro"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, PL).replaceFirstChar { it.titlecase(PL) }
    }
    return "$prefix · ${date.format(DAY_FMT)}"
}

/**
 * Karta dnia z samą informacją szkoły. Dawniej zawsze "Brak zastępstw dla Twojej klasy", także
 * wieczorem, gdy dzisiejsze zastępstwa były, ale już minęły (schowane z zakładki), i gdy zmiany
 * dotyczyły tylko innych grup klasy.
 */
internal fun emptyDayText(passed: Int, otherGroups: Int): String = when {
    passed == 1 -> "Dzisiejsze zastępstwo już minęło. Jest w planie lekcji."
    passed > 1 -> "Dzisiejsze zastępstwa już minęły. Są w planie lekcji."
    otherGroups > 0 -> "Brak zastępstw dla Twoich grup"
    else -> "Brak zastępstw dla Twojej klasy"
}
