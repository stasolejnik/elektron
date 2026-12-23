package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository
import pl.zse.bydgoszcz.elektron.domain.model.FreeRooms
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoomNames
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import java.time.LocalDate
import java.time.LocalTime
import java.text.Collator
import java.util.Locale
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Plany nauczycieli i sal oraz wolne sale. Listy nauczycieli i sal pochodzą z listy planów zapisanej przy
 * synchronizacji; same plany - z sieci na żądanie ([SchoolSchedulesRepository], zapis na dobę).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SchoolPlansViewModel @Inject constructor(
    private val timetable: TimetableRepository,
    private val schedules: SchoolSchedulesRepository,
    private val substitutions: SubstitutionsRepository
) : ViewModel() {

    data class Person(val id: String, val name: String, val code: String, val sortKey: String)
    data class Place(val id: String, val label: String, val description: String?, val guardians: String?)

    private val collator: Collator = Collator.getInstance(Locale.forLanguageTag("pl-PL"))

    val teachers: StateFlow<List<Person>?> = timetable.observeTeachers().map { list ->
        list.mapNotNull(::person).sortedWith(compareBy(collator) { it.sortKey })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val rooms: StateFlow<List<Place>?> = timetable.observeRooms().map { list ->
        list.mapNotNull(::place).sortedWith(compareBy<Place>({ it.label.toIntOrNull() == null }, { it.label.toIntOrNull() ?: 0 }, { it.label.lowercase() }))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var roomList: List<SchoolRoom> = emptyList()

    // --- Plan jednego nauczyciela / sali ---

    sealed interface ScheduleState {
        data object Loading : ScheduleState
        data class Ready(val loaded: SchoolSchedulesRepository.Loaded, val refreshing: Boolean = false) : ScheduleState
        data class Failed(val message: String) : ScheduleState
    }

    private val _schedule = MutableStateFlow<Pair<String, ScheduleState>?>(null)
    val schedule: StateFlow<Pair<String, ScheduleState>?> = _schedule.asStateFlow()
    private var scheduleJob: Job? = null

    fun open(id: String, force: Boolean = false) {
        val previous = _schedule.value?.takeIf { it.first == id }?.second as? ScheduleState.Ready
        _schedule.value = id to (previous?.copy(refreshing = true) ?: ScheduleState.Loading)
        scheduleJob?.cancel()
        scheduleJob = viewModelScope.launch {
            // Zapisany plan (choćby sprzed tygodnia) od razu, a nowy w tle - przy słabej sieci plan nauczyciela
            // dawniej ładował się do 30 s, zanim pokazała się zapisana kopia.
            if (previous == null) runCatchingCancellable { schedules.cached(id) }.getOrNull()?.let { stored ->
                if (_schedule.value?.first == id) _schedule.value = id to ScheduleState.Ready(stored, refreshing = true)
            }
            val state = runCatchingCancellable { schedules.get(id, force) }.fold({ ScheduleState.Ready(it) }, {
                (_schedule.value?.takeIf { s -> s.first == id }?.second as? ScheduleState.Ready)?.copy(refreshing = false)
                    ?: ScheduleState.Failed(errorMessage(it))
            })
            if (_schedule.value?.first == id) _schedule.value = id to state
        }
    }

    /** Zastępstwa wszystkich klas z dnia [date] - do planu nauczyciela / sali. */
    fun substitutions(date: LocalDate): Flow<List<Substitution>> =
        substitutions.observeForDay(date)

    fun close() {
        scheduleJob?.cancel()
        _schedule.value = null
    }

    // --- Wolne sale ---

    data class FreeState(
        val days: List<LocalDate> = emptyList(),
        val date: LocalDate? = null,
        val number: Int? = null,
        /** Numery lekcji z godzinami (ze wczytanych planów sal). */
        val bells: Map<Int, Pair<LocalTime, LocalTime>> = emptyMap(),
        val progress: Pair<Int, Int>? = null,
        val result: FreeRooms.Result? = null,
        val fetchedAt: Long? = null,
        val offline: Boolean = false,
        val error: String? = null,
        val dayOff: String? = null,
        /** Część stron sal ma nowy układ - wynik z zapisanych planów albo niepełny. */
        val pageChanged: Boolean = false,
        /** Wynik z zapisanych planów, a w tle trwa sprawdzanie, czy plany sal się zmieniły. */
        val refreshing: Boolean = false
    )

    private val _free = MutableStateFlow(FreeState())
    val free: StateFlow<FreeState> = _free.asStateFlow()
    private var batch: SchoolSchedulesRepository.Batch? = null
    private var freeJob: Job? = null
    private var regularBells = emptyMap<Int, Pair<LocalTime, LocalTime>>()
    /** Zastępstwa wybranego dnia - jedno źródło dla wyniku i jego odświeżania (zmiana zapisana między dwoma odczytami ginęła). */
    @Volatile private var daySubs: Pair<LocalDate, List<Substitution>>? = null
    private val _changes = MutableStateFlow<Map<LocalDate, ShortenedLessons.Day>?>(null)
    /** Zmienione godziny z informacji szkoły; null - jeszcze nie odczytane (od nich zależy dzień startowy planu). */
    val changes = _changes.asStateFlow()

    init {
        viewModelScope.launch {
            substitutions.observeNotices(LocalDate.ofEpochDay(0)).map { notices ->
                notices.mapNotNull { (date, notice) ->
                    ShortenedLessons.detect(notice.text, date)?.let { date to it }
                }.toMap()
            }.flowOn(Dispatchers.Default).catch {
                Log.w(TAG, "Nie udało się odczytać informacji szkoły")
                if (_changes.value == null) _changes.value = emptyMap()
            }.collect { days ->
                val date = _free.value.date
                val changed = date != null && days[date] != _changes.value?.get(date)
                _changes.value = days
                if (date != null && changed && batch != null) selectDay(date)
            }
        }
        // Zastępstwa pobrane przy otwartej liście: sala, do której przeniesiono zajęcia, od razu z niej znika.
        viewModelScope.launch {
            _free.map { it.date }.distinctUntilChanged()
                .flatMapLatest { date ->
                    if (date == null) emptyFlow() else substitutions.observeForDay(date).catch {
                        Log.w(TAG, "Nie udało się odczytać zastępstw")
                        emit(emptyList())
                    }.map { date to it }
                }
                .distinctUntilChanged()
                .collect { daySubs = it; recompute() }
        }
    }

    private fun bellsFor(date: LocalDate?) = changes.value?.get(date)?.activeBells(regularBells) ?: regularBells

    /** Wczytuje plany wszystkich sal (z zapisu albo z sieci) i liczy wolne sale na bieżącą/najbliższą lekcję. */
    fun loadFree(force: Boolean = false) {
        // Nowy dzień (np. aplikacja otwarta przez noc): lista dni od dzisiaj, a lekcja wybrana wczoraj nie zostaje -
        // domyślnie trwająca albo najbliższa. Także wtedy, gdy poprzednie sprawdzenie planów jeszcze trwa w tle.
        val today = nextSchoolDays(AppClock.today())
        val newDay = _free.value.days.firstOrNull() != today.first()
        if (newDay) _free.value = _free.value.copy(days = today, date = today.first(), number = null, result = null, dayOff = null)
        if (freeJob?.isActive == true) {
            // Wynik mógł już trafić na ekran, choć zadanie jeszcze się kończy.
            // Bez przeliczenia dla nowego dnia zostawał wtedy pusty ekran.
            if (newDay) batch?.let { show(it, _free.value.refreshing) }
            return
        }
        // Powrót do zakładki: plany sal już wczytane (świeże) - bez ponownego ładowania i migającego postępu.
        val loaded = batch
        if (!force && loaded != null && loaded.schedules.isNotEmpty() && loaded.failed == 0 && !loaded.offline &&
            loaded.isFresh() && _free.value.date in _free.value.days) {
            if (newDay) show(loaded) else recompute()
            return
        }
        freeJob = viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            roomList = runCatchingCancellable { timetable.observeRooms().first() }.getOrDefault(emptyList())
                .filter { ID.matches(it.id) }
            val ids = roomList.map { it.id }
            if (ids.isEmpty()) {
                _free.value = _free.value.copy(error = "Brak listy sal. Odśwież plan lekcji i spróbuj ponownie.")
                return@launch
            }
            // Zapisane plany sal (choćby sprzed tygodnia) - wynik od razu, a odświeżenie idzie w tle bez paska postępu.
            // Plany sal zmieniają się kilka razy w roku, a pełne pobranie 72 stron trwało ok. 5 s przy każdym otwarciu.
            val cached = if (force) null else runCatchingCancellable { schedules.cachedAll(ids) }.getOrNull()
                ?.takeIf { it.schedules.size * 10 >= ids.size * 9 }
            if (cached != null) {
                show(cached, refreshing = true)
                Log.i(TAG, "Wolne sale z zapisanych planów po ${SystemClock.elapsedRealtime() - started} ms")
            } else _free.value = _free.value.copy(progress = 0 to ids.size, error = null)
            // Bez nowego eksportu planu od ostatniego sprawdzenia: jedno zapytanie o listę planów zamiast 72 o plany sal.
            // Brak sieci już przy liście - zostaje wynik z zapisanych planów, bez czekania na kolejne zapytania.
            // Wszystkie plany sprawdzone w ciągu doby - getAll i tak nie pyta serwera, zapytanie o listę jest zbędne.
            val stale = cached != null && !cached.isFresh()
            if (cached != null && stale) {
                val export = runCatchingCancellable { schedules.exportTime() }
                if (export.isFailure) {
                    _free.value = _free.value.copy(refreshing = false, offline = true)
                    Log.i(TAG, "Wolne sale: brak połączenia, zostają zapisane plany (${SystemClock.elapsedRealtime() - started} ms)")
                    return@launch
                }
                export.getOrNull()?.let { schedules.confirmCurrent(ids, it) }
            }
            val loaded = runCatchingCancellable {
                schedules.getAll(ids, force) { done, total -> if (cached == null) _free.value = _free.value.copy(progress = done to total) }
            }.getOrElse { e ->
                _free.value = if (cached != null) _free.value.copy(refreshing = false)
                    else _free.value.copy(progress = null, error = SyncErrors.userMessage(e))
                return@launch
            }
            if (loaded.schedules.isEmpty()) {
                _free.value = if (cached != null) _free.value.copy(refreshing = false, offline = true)
                    else _free.value.copy(progress = null, error = if (loaded.pageChanged) PAGE_CHANGED
                        else "Nie udało się pobrać planów sal. Sprawdź połączenie z internetem.")
                return@launch
            }
            show(loaded)
            Log.i(TAG, "Wolne sale: plany sal sprawdzone po ${SystemClock.elapsedRealtime() - started} ms")
        }
    }

    /**
     * Wynik z zestawu planów sal: godziny lekcji, domyślny dzień i lekcja, wolne sale. [refreshing] - wynik z zapisanych
     * planów, a sprawdzanie trwa (w tym samym stanie, żeby stopka nie mignęła "Plany pobrane").
     */
    private fun show(loaded: SchoolSchedulesRepository.Batch, refreshing: Boolean = false) {
        batch = loaded
        regularBells = loaded.schedules.values.flatMap { it.schedule.bells.entries }
            .groupBy({ it.key }, { it.value }).mapValues { (_, v) -> v.first() }.toSortedMap()
        var state = _free.value
        // Dziś po ostatniej lekcji - od razu następny dzień nauki.
        val lastEnd = bellsFor(state.date).values.maxOfOrNull { it.second }
        if (state.number == null && state.date == AppClock.today() && regularBells.isNotEmpty() &&
            (lastEnd == null || AppClock.time() >= lastEnd))
            state.days.getOrNull(1)?.let { state = state.copy(date = it) }
        val bells = bellsFor(state.date)
        val number = state.number?.takeIf { it in bells } ?: defaultNumber(state.date ?: AppClock.today(), bells)
        _free.value = state.copy(progress = null, error = null, bells = bells, number = number, refreshing = refreshing,
            result = state.result.takeIf { state.bells == bells && state.number == number },
            fetchedAt = loaded.oldest, offline = loaded.offline, pageChanged = loaded.pageChanged)
        recompute()
    }

    fun selectDay(date: LocalDate) {
        val state = _free.value
        val bells = bellsFor(date)
        val number = state.number?.takeIf { date == state.date && it in bells } ?: defaultNumber(date, bells)
        _free.value = state.copy(date = date, result = null, dayOff = null, number = number, bells = bells)
        recompute()
    }

    fun selectNumber(number: Int) {
        _free.value = _free.value.copy(number = number, result = null)
        recompute()
    }

    private fun recompute() {
        val state = _free.value
        val date = state.date ?: return
        val number = state.number ?: return
        val loaded = batch ?: return
        val dayOff = SchoolCalendar.dayOff(date)?.takeIf { SchoolCalendar.isDayOff(date) }
        val daySubs = daySubs?.takeIf { it.first == date }?.second ?: return   // wynik po odczycie zastępstw tego dnia
        val subs = daySubs.filter { it.lessonNumber == number }.map { it.roomOrInfo }
        // Zastępstwa na późniejszych lekcjach kończą "wolna do" (sala zajęta przez przeniesione zajęcia).
        val later = daySubs.filter { it.lessonNumber > number }.groupBy({ it.lessonNumber }, { it.roomOrInfo })
        val last = state.bells.keys.maxOrNull() ?: number
        val result = FreeRooms.compute(roomList, loaded.schedules.mapValues { it.value.schedule }, date.dayOfWeek.value, number, last, subs, later)
        if (batch === loaded && _free.value.date == date && _free.value.number == number && _free.value.bells == state.bells) {
            _free.value = _free.value.copy(result = result, dayOff = dayOff)
        }
    }

    companion object {
        private const val TAG = "SchoolPlans"

        /** Strony planów nauczycieli i sal w nowym układzie (parser ich nie zna). */
        const val PAGE_CHANGED = "Strona szkoły z planami nauczycieli i sal zmieniła wygląd. Poprawka pojawi się w aktualizacji aplikacji."

        internal fun errorMessage(e: Throwable): String =
            if (e is pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException) PAGE_CHANGED else SyncErrors.userMessage(e)

        private val ID = Regex("^[ns]\\d{1,4}$")
        private val URL_ID = Regex("([ns]\\d{1,4})\\.html")

        /** Id planu z adresu ("…/plany/n12.html", "n12.html"). */
        fun idOf(url: String?): String? = url?.let { URL_ID.find(it)?.groupValues?.get(1) }

        internal fun person(t: Teacher): Person? {
            val id = idOf(t.url) ?: return null
            val name = TeacherAliases.schoolName(t.fullName) ?: t.fullName.trim()
            // Sortowanie po nazwisku: "M. Kowalska" -> "Kowalska M."
            val surname = name.substringAfterLast(". ", name)
            return Person(id, name, t.code, "$surname $name")
        }

        internal fun place(r: SchoolRoom): Place? {
            val id = r.id.takeIf { ID.matches(it) } ?: idOf(r.url) ?: return null
            val parts = SchoolRoomNames.parts(r.name)
            return Place(id, parts.label, parts.description, parts.guardians)
        }

        /** Dni, na które można sprawdzić dostępność sal. */
        fun nextSchoolDays(today: LocalDate): List<LocalDate> = SchoolCalendar.schoolDaysFrom(today).take(5).toList()

        /** Dziś: trwająca albo najbliższa lekcja; inny dzień albo po lekcjach - pierwsza lekcja od 1. */
        fun defaultNumber(date: LocalDate, bells: Map<Int, Pair<LocalTime, LocalTime>>): Int? {
            if (bells.isEmpty()) return null
            if (date == AppClock.today()) {
                val now = AppClock.time()
                bells.entries.firstOrNull { now < it.value.second }?.let { return it.key }
            }
            return bells.keys.firstOrNull { it >= 1 } ?: bells.keys.first()
        }
    }
}
