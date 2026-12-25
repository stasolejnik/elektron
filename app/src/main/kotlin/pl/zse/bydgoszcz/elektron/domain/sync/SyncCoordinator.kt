package pl.zse.bydgoszcz.elektron.domain.sync

import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.domain.model.ClassListChange
import pl.zse.bydgoszcz.elektron.domain.model.ClassMismatchException
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable

import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import androidx.room.withTransaction
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import pl.zse.bydgoszcz.elektron.work.LessonReminderScheduler
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import pl.zse.bydgoszcz.elektron.work.SubstitutionNotifier
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.data.local.SyncStateEntity
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotices
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionNotice
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Co pobrać: źródła (klucze z SyncOutcome) i od jakiej daty plan (tydzień oglądany w Planie).
 * Dwa żądania są "tą samą pracą" tylko przy równych źródłach i dacie.
 */
data class SyncRequest(val sources: Set<String>, val anchorDate: LocalDate = LocalDate.now(AppClock.schoolZone), val background: Boolean = false,
    /** Otwarcie aplikacji: jak w tle, ale zastępstwa zawsze (bez rzadszego sprawdzania nocą i w dni wolne). */
    val onOpen: Boolean = false) {
    companion object {
        val ALL_SOURCES = setOf(SyncOutcome.SIDEBAR, SyncOutcome.TIMETABLE, SyncOutcome.SUBSTITUTIONS, SyncOutcome.ANNOUNCEMENTS)
        fun full(anchorDate: LocalDate = LocalDate.now(AppClock.schoolZone), background: Boolean = false) = SyncRequest(ALL_SOURCES, anchorDate, background)
        fun of(vararg sources: String, anchorDate: LocalDate = LocalDate.now(AppClock.schoolZone)) = SyncRequest(sources.toSet(), anchorDate)
    }
}

/**
 * Jedyne miejsce synchronizacji ze stronami szkoły (dawniej sześć osobnych wersji: SyncWorker,
 * wybór klasy i odświeżanie na czterech ekranach - każda inaczej obsługiwała błędy, flagi
 * i przypomnienia, a równoległe przebiegi gasiły sobie flagę "trwa synchronizacja").
 *
 * - Praca idzie we własnym zasięgu koordynatora, jedna naraz (Mutex). Wywołanie z takim samym
 *   [SyncRequest] jak trwająca/czekająca praca dołącza do niej zamiast pobierać drugi raz.
 * - Anulowanie wołającego (zamknięty ekran, zatrzymany worker) nie przerywa pracy, na którą
 *   czekają inni; praca kończy się, gdy odejdzie ostatni oczekujący.
 * - Zmiana klasy / reset danych przerywa trwające prace (ich wołający dostają
 *   [SyncOutcome.INTERRUPTED]) i dopiero potem - pod tą samą blokadą - czyści bazę.
 * - Po każdej pracy, w jednym miejscu: markLoaded, lastSyncAt, lastSyncError, powiadomienia,
 *   przypomnienia i widżety.
 */
@Singleton
class SyncCoordinator @Inject constructor(
    private val settings: SettingsRepository,
    private val timetableRepo: TimetableRepository,
    private val substitutionsRepo: SubstitutionsRepository,
    private val announcementsRepo: AnnouncementsRepository,
    private val notificationsRepo: NotificationsRepository,
    private val substitutionNotifier: SubstitutionNotifier,
    private val sink: NotificationSink,
    private val widgetUpdater: WidgetUpdater,
    private val reminders: LessonReminderScheduler,
    private val db: AppDatabase
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val workMutex = Mutex()
    private val lock = Any()
    private val flights = mutableListOf<Flight>()
    private val running = MutableStateFlow(0)
    /** Zegar do reguły nocnej synchronizacji w tle (testy podają stałą godzinę). */
    internal var localTime: () -> LocalTime = { LocalTime.now(AppClock.schoolZone) }
    /** Data do reguły dni bez lekcji (testy podają stały dzień lekcyjny). */
    internal var localDate: () -> LocalDate = { LocalDate.now(AppClock.schoolZone) }
    val operationError = MutableStateFlow<String?>(null)
    fun refreshLocalPlan() {
        reminders.requestReschedule()
        widgetUpdater.requestUpdate()
    }

    fun consumeOperationError() { operationError.value = null }

    /** Praca: [request] (null - zmiana klasy), liczba czekających wołających; [started] - nie czeka już na poprzednią pracę. */
    private class Flight(val request: SyncRequest?, val pinned: Boolean, val deferred: Deferred<SyncOutcome>, val started: AtomicBoolean) {
        var waiters = 0
    }

    /**
     * Trwa synchronizacja - tylko w pamięci i ustawiana wyłącznie tutaj (licznik prac, więc nikt
     * nie gasi cudzej). Nowy proces zawsze zaczyna od false - bez zerowania przy starcie.
     */
    val isSyncing: Flow<Boolean> = running.map { it > 0 }.distinctUntilChanged()
    fun observeSourceError(source: String): Flow<String?> = db.syncStateDao().observe("source_$source")
        .map { it?.takeIf { state -> state.status == "error" }?.message }
    fun observeSourceLastSuccess(source: String): Flow<Instant?> = combine(
        db.syncStateDao().observe("source_${source}_success"), db.syncStateDao().observe("source_$source")
    ) { success, latest -> (success ?: latest?.takeIf { it.status == "ok" })?.lastSyncEpochSeconds?.let(Instant::ofEpochSecond) }


    /**
     * Pierwsza synchronizacja wybranej klasy jeszcze trwa / jeszcze się nie odbyła: plan nie jest
     * oznaczony jako pobrany (zmiana klasy i reset czyszczą "loaded" i komunikat błędu), a przy
     * tym trwa synchronizacja albo nie ma komunikatu o błędzie. Z trwałych danych - po zabiciu
     * procesu między wyczyszczeniem bazy a pobraniem planu UI nadal pokazuje ładowanie, a nie
     * "brak lekcji". Po nieudanej próbie (np. bez internetu) - false, więc ekran grup pokazuje
     * błąd z "Spróbuj ponownie" zamiast kręcić się bez końca.
     */
    val initialSyncPending: Flow<Boolean> = combine(
        settings.selectedClassId,
        notificationsRepo.observeLoadedResources(),
        notificationsRepo.observeLastSyncError(),
        running
    ) { cid, loaded, error, active ->
        cid != null && SyncOutcome.TIMETABLE !in loaded && (active > 0 || error == null)
    }.distinctUntilChanged()

    /**
     * Synchronizuje [request] (albo dołącza do takiej samej trwającej pracy) i zwraca wynik.
     * Anulowanie wołającego leci dalej; przerwanie przez zmianę klasy = [SyncOutcome.INTERRUPTED].
     *
     * [pushSignal] - push o zmianie na stronie szkoły: trwająca praca mogła pobrać stronę jeszcze przed zmianą, więc
     * dołączamy tylko do takiej, która dopiero czeka. Dawniej nowe zastępstwo pokazywał wtedy dopiero cykliczny przebieg.
     */
    suspend fun sync(request: SyncRequest, pushSignal: Boolean = false): SyncOutcome {
        val flight = synchronized(lock) {
            // Praca utworzona, a jeszcze nieuruchomiona (LAZY) nie jest isActive - też dołączamy; przerwana już nie.
            val existing = flights.firstOrNull {
                it.request == request && !it.deferred.isCompleted && !it.deferred.isCancelled && !(pushSignal && it.started.get())
            }
            (existing ?: newFlight(request, pinned = false) { doSync(request, notify = true) })
                .also { it.waiters++ }
        }
        flight.deferred.start()
        try {
            return flight.deferred.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()      // anulowano NAS - dalej
            return SyncOutcome.INTERRUPTED                 // anulowano pracę (zmiana klasy / reset)
        } finally {
            release(flight)
        }
    }

    /**
     * Otwarcie aplikacji (powrót na ekran): odświeżenie tego, na co przyszła pora (reguła jak w tle -
     * zastępstwa zawsze, plan co 6 h, ogłoszenia co godzinę), najwyżej raz na [OPEN_SYNC_GAP_SECONDS].
     * Dawniej ekran pokazywał dane z ostatniej synchronizacji w tle, którą system przy oszczędzaniu
     * baterii potrafił odłożyć o godziny.
     */
    suspend fun syncOnOpen(now: Instant = Instant.now()): SyncOutcome? {
        if (settings.selectedClassId.first() == null) return null
        val last = observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).first()
        if (!shouldSyncOnOpen(last, now)) return null
        return sync(SyncRequest.full(background = true).copy(onOpen = true))
    }

    /** Wybór klasy i pierwsza synchronizacja jej danych (praca nie zależy od żadnego ekranu). */
    fun selectClass(classId: String) = startClassChange(classId, reset = false)

    /**
     * Czyści lokalną bazę (cache ze strony szkoły + stan synchronizacji) i pobiera dane od nowa.
     * Ustawienia (DataStore) zostają. Wyczyszczony stan = pierwsza synchronizacja bez powiadomień.
     */
    fun resetCacheAndResync(classId: String) = startClassChange(classId, reset = true)

    private fun startClassChange(classId: String, reset: Boolean) {
        synchronized(lock) {
            val previous = flights.toList()
            previous.forEach { it.deferred.cancel() }      // czekający dostaną INTERRUPTED
            newFlight(SyncRequest.full(), pinned = true) {
                // Dopiero gdy przerwane prace się zakończą (łącznie ze sprzątaniem) - inaczej
                // clearAllTables mogłoby trafić w środek zapisu.
                previous.forEach { it.deferred.join() }
                classChange(classId, reset)
            }.deferred.start()
        }
    }

    private fun newFlight(request: SyncRequest?, pinned: Boolean, block: suspend () -> SyncOutcome): Flight {
        val started = AtomicBoolean()
        val deferred = scope.async(start = CoroutineStart.LAZY) {
            workMutex.withLock {
                started.set(true)
                running.update { it + 1 }
                try {
                    block()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    Log.w(TAG, "Nie udało się zakończyć synchronizacji", e)
                    val message = SyncErrors.userMessage(e)
                    if (pinned) operationError.value = "Nie udało się zapisać zmiany lub odczytać danych. Spróbuj ponownie."
                    runCatchingCancellable {
                        notificationsRepo.setLastSyncError(message)
                    }
                    SyncOutcome(failures = (request?.sources ?: SyncRequest.ALL_SOURCES).associateWith { e })
                } finally { running.update { it - 1 } }
            }
        }
        val flight = Flight(request, pinned, deferred, started)
        flights += flight
        deferred.invokeOnCompletion { synchronized(lock) { flights.remove(flight) } }
        return flight
    }

    private fun release(flight: Flight) = synchronized(lock) {
        flight.waiters--
        // Ostatni oczekujący odszedł (np. zamknięty ekran) - praca nikomu niepotrzebna.
        if (flight.waiters <= 0 && !flight.pinned && flight.deferred.isActive) flight.deferred.cancel()
    }

    /**
     * Nowy rok szkolny: wybrana klasa zniknęła z listy albo jej identyfikator ma teraz inna klasa.
     * Bez klasy aplikacja pokazuje wybór klasy z wyjaśnieniem; plan starej klasy jest usuwany.
     * Zwraca true, gdy klasa została odznaczona.
     */
    private suspend fun classListChanged(classId: String, before: String?, notify: Boolean): Boolean {
        if (!ClassListChange.selectedIsStale(classId, before, timetableRepo.lastSidebarClasses())) return false
        Log.i(TAG, "Lista klas się zmieniła - ponowny wybór klasy")
        runCatchingCancellable {
            settings.setClassListChangedFrom(before ?: "")
            settings.clearSelectedClass()
            timetableRepo.forgetClass(classId)
        }.onFailure { Log.w(TAG, "Nie udało się odznaczyć klasy po zmianie listy", it) }
        // Dotknięcie otwiera aplikację - bez klasy pokazuje ona wybór klasy z wyjaśnieniem.
        if (notify) runCatchingCancellable {
            sink.postGeneric("Wybierz klasę ponownie",
                "Lista klas na stronie szkoły się zmieniła (nowy rok szkolny?). Otwórz eLektron i wybierz swoją klasę.", "dashboard")
        }
        return true
    }

    private suspend fun savedClassName(classId: String): String? =
        timetableRepo.observeClasses().first().firstOrNull { it.id == classId }?.shortName

    private suspend fun classChange(classId: String, reset: Boolean): SyncOutcome {
        // Przed czyszczeniem bazy (reset usuwa też listę klas). Drugie "Wyczyść dane podręczne", zanim lista się pobrała: nazwa
        // z ustawień - bez niej aplikacja nie rozpozna zastępstw klasy ani tego, że jej identyfikator dostała inna klasa.
        val name = runCatchingCancellable {
            savedClassName(classId) ?: settings.selectedClassName.first().takeIf { settings.selectedClassId.first() == classId }
        }.getOrNull()
        settings.setSelectedClassId(classId)
        runCatchingCancellable { settings.setClassListChangedFrom(null); settings.setSelectedClassName(name) }
        if (reset) announcementsRepo.resetArchive { db.withTransaction {
            val sql = db.openHelper.writableDatabase
            listOf("lesson_groups", "lessons", "substitutions", "school_classes", "teachers", "rooms",
                "notifications", "sync_state", "school_notices").forEach { sql.execSQL("DELETE FROM `$it`") }
            sql.execSQL("DELETE FROM announcements WHERE isFavorite = 0")
        } }
        // Zapis wyboru musi się udać przed czyszczeniem metadanych starej klasy.
        // Następnie synchronizacja nowej klasy ustala jej stan pobrania.
        notificationsRepo.clearLoaded()
        notificationsRepo.setLastSyncError(null)
        // Pierwsza synchronizacja po zmianie klasy nie wysyła powiadomień - tylko zapisuje stan.
        return doSync(SyncRequest.full(), notify = false)
    }

    /** Jedna praca: źródła równolegle, potem wspólne kroki. Wołana pod [workMutex]. */
    private suspend fun doSync(request: SyncRequest, notify: Boolean): SyncOutcome {
        val classId = settings.selectedClassId.first()
        val now = Instant.now().epochSecond
        fun sourceKey(source: String): String = if (source == SyncOutcome.TIMETABLE)
            "source_${source}_${classId}"
            else "source_$source"
        val loaded = notificationsRepo.observeLoadedResources().first()
        val time = localTime()
        val restDay = BackgroundSyncPolicy.isRestDay(localDate(), time)
        val sources = request.sources.filterTo(mutableSetOf()) { source ->
            val last = db.syncStateDao().get(sourceKey(source))
            // Ogłoszenia: odstęp także od nieudanej próby - trwale nieczytelny kanał RSS był
            // pobierany przy każdym przebiegu (co 15 min, także w nocy). Plan i zastępstwa po
            // błędzie nadal są ponawiane od razu.
            val announcements = source == SyncOutcome.ANNOUNCEMENTS
            // Niepełna strona zastępstw (kilka nieczytelnych wierszy) to pobrane dane z ostrzeżeniem,
            // a nie awaria: zwykły odstęp, zamiast pobierania co 15 min także w nocy.
            val reference = if (announcements) last?.lastSyncEpochSeconds
                else last?.takeIf { it.status == "ok" || IncompleteSchoolDataException.isWarning(it.message) }?.lastSyncEpochSeconds
            // Nigdy nie pobrane - od razu (także ogłoszenia, dopóki nie było nieudanej próby).
            val neverLoaded = source != SyncOutcome.SIDEBAR && source !in loaded && !(announcements && last?.status == "error")
            // Nowy układ strony szkoły nie zniknie do aktualizacji aplikacji: w tle najwyżej co godzinę (dawniej każdy
            // telefon pobierał ją co 15 min, także w nocy, aż do nowej wersji - w F-Droid nawet kilka dni).
            val pageChanged = last?.status == "error" && SchoolPageChangedException.isPageChanged(last.message)
            when {
                !request.background || neverLoaded || (request.onOpen && source == SyncOutcome.SUBSTITUTIONS) -> true
                pageChanged -> now - last.lastSyncEpochSeconds !in 0 until BackgroundSyncPolicy.PAGE_CHANGED_INTERVAL
                else -> BackgroundSyncPolicy.isDue(source, reference, now, time, restDay)
            }
        }
        val failed = ConcurrentHashMap<String, Throwable>()
        val ok = ConcurrentHashMap.newKeySet<String>()
        fun Result<Unit>.record(key: String) {
            onSuccess { ok += key }
            onFailure { Log.w(TAG, "$key: synchronizacja nieudana", it); failed[key] = it }
        }
        // Informacje szkoły przed pobraniem strony zastępstw - powiadomienie o nowych i zmienionych. Bez listy klas treść ma też
        // linie innych klas, więc nie jest punktem odniesienia.
        val noticesBefore = if (SyncOutcome.SUBSTITUTIONS in sources && timetableRepo.observeClasses().first().isNotEmpty())
            runCatchingCancellable { substitutionsRepo.observeNotices(LocalDate.now(AppClock.schoolZone)).first() }.getOrNull()
            else null
        // Nazwa wybranej klasy przed pobraniem - do wykrycia nowego roku szkolnego (ClassListChange) także
        // wtedy, gdy plan idzie bez listy klas. Pusta baza (kopia zapasowa ją pomija): nazwa z ustawień.
        val classBefore = if (classId != null && (SyncOutcome.SIDEBAR in sources || SyncOutcome.TIMETABLE in sources))
            // Najpierw nazwa z ustawień: zapisuje się dopiero po pobranym planie, a nazwę w bazie lista klas zmienia
            // od razu - po przerwanej synchronizacji przenumerowana klasa nie byłaby już wykryta.
            runCatchingCancellable { settings.selectedClassName.first()?.takeIf { it.isNotBlank() } ?: savedClassName(classId) }.getOrNull()
            else null
        try {
            coroutineScope {
                // Wynik listy klas (udana?) - plan innej klasy wolno zapisać tylko po świeżo pobranej liście.
                val sidebarJob = if (SyncOutcome.SIDEBAR in sources) async {
                    timetableRepo.syncSidebar().also { it.record(SyncOutcome.SIDEBAR) }.isSuccess
                } else null
                val timetableJob = if (SyncOutcome.TIMETABLE in sources && classId != null) launch {
                    // Plan dopiero po liście klas: pod identyfikatorem, który dostała inna klasa, pobrałby się jej plan.
                    sidebarJob?.join()
                    if (sidebarJob != null && classListChanged(classId, classBefore, notify)) return@launch
                    var plan = timetableRepo.syncTimetable(classId, request.anchorDate, classBefore)
                    if (plan.exceptionOrNull() is ClassMismatchException) {
                        // Plan innej klasy: w tle listy klas mogło nie być w żądaniu (co 24 h, plan co 6 h).
                        // Nieudana lista w tym żądaniu też się nie liczy: zapamiętana lista może być sprzed zmiany numeracji.
                        val listOk = sidebarJob?.await() ?: timetableRepo.syncSidebar().also { it.record(SyncOutcome.SIDEBAR) }.isSuccess
                        if (listOk) {
                            if (classListChanged(classId, classBefore, notify)) return@launch
                            // Lista potwierdza klasę - nietypowy tytuł strony, a nie cudzy plan.
                            plan = timetableRepo.syncTimetable(classId, request.anchorDate)
                        }
                    }
                    plan.record(SyncOutcome.TIMETABLE)
                } else null
                if (sidebarJob != null && classId != null && SyncOutcome.TIMETABLE !in sources) launch {
                    sidebarJob.join()
                    classListChanged(classId, classBefore, notify)
                }
                // Zastępstwa po zapisie planu: wpisy bez klasy (zajęcia łączone) są przypisywane według
                // zapisanego planu - przy pierwszej synchronizacji (wybór klasy, czyszczenie danych)
                // plan jeszcze się zapisywał i takie zastępstwa znikały do kolejnego pobrania. Lista
                // nauczycieli (sidebar) daje pełne nazwiska do dopasowania - bez niej to samo.
                if (SyncOutcome.SUBSTITUTIONS in sources) launch {
                    sidebarJob?.join()
                    timetableJob?.join()
                    substitutionsRepo.syncAll().record(SyncOutcome.SUBSTITUTIONS)
                }
                if (SyncOutcome.ANNOUNCEMENTS in sources) launch { announcementsRepo.syncAll().record(SyncOutcome.ANNOUNCEMENTS) }
            }
            // Nazwa wybranej klasy na potrzeby kopii zapasowej (także po aktualizacji z wersji bez tego zapisu).
            // Tylko po planie pobranym w tej synchronizacji (potwierdza klasę), nie po samej liście klas.
            if (classId != null && SyncOutcome.TIMETABLE in ok && settings.selectedClassId.first() == classId) runCatchingCancellable {
                savedClassName(classId)?.takeIf { it != settings.selectedClassName.first() }?.let { settings.setSelectedClassName(it) }
            }.onFailure { Log.w(TAG, "Nie udało się zapisać nazwy klasy", it) }
            val outcome = SyncOutcome(ok.toSet(), failed.toMap())
            // Zastępstwa zapisane mimo kilku nieczytelnych wierszy (repozytorium zgłasza to wyjątkiem
            // po zapisie): dla powiadomień, "sprawdzono" i stanu pobrania to udane pobranie.
            // Dawniej taka strona blokowała powiadomienia o zastępstwach (także z pusha).
            val subsWritten = SyncOutcome.SUBSTITUTIONS in outcome.succeeded ||
                outcome.failures[SyncOutcome.SUBSTITUTIONS] is IncompleteSchoolDataException
            val written = if (subsWritten) outcome.succeeded + SyncOutcome.SUBSTITUTIONS else outcome.succeeded
            if (SyncOutcome.TIMETABLE in outcome.succeeded && classId != null) {
                runCatchingCancellable { dropStaleGroupChoices(classId) }
                    .onFailure { Log.w(TAG, "Nie udało się sprawdzić wyborów grup", it) }
            }
            for (source in outcome.succeeded) {
                db.syncStateDao().upsert(SyncStateEntity(
                    sourceKey(source), now, "ok", null))
                db.syncStateDao().upsert(SyncStateEntity(
                    "${sourceKey(source)}_success", now, "ok", null))
            }
            if (subsWritten && SyncOutcome.SUBSTITUTIONS !in outcome.succeeded) {
                db.syncStateDao().upsert(SyncStateEntity(
                    "${sourceKey(SyncOutcome.SUBSTITUTIONS)}_success", now, "ok", null))
            }
            for (source in outcome.failures.keys) {
                val previous = db.syncStateDao().get(sourceKey(source))
                if (previous?.status == "ok" && db.syncStateDao().get("${sourceKey(source)}_success") == null)
                    db.syncStateDao().upsert(previous.copy(key = "${sourceKey(source)}_success"))
                db.syncStateDao().upsert(SyncStateEntity(
                    sourceKey(source), now, "error", SyncOutcome.errorMessage(mapOf(source to outcome.failures.getValue(source))) ?: SyncErrors.userMessage(outcome.failures.getValue(source))))
            }
            for (key in listOf(SyncOutcome.TIMETABLE, SyncOutcome.SUBSTITUTIONS, SyncOutcome.ANNOUNCEMENTS)) {
                if (key in written) notificationsRepo.markLoaded(key)
            }
            // Komunikat tylko gdy praca dotyczyła planu albo zastępstw - odświeżenie samych
            // ogłoszeń nie kasuje komunikatu o niedziałającym planie.
            if (SyncOutcome.TIMETABLE in sources || SyncOutcome.SUBSTITUTIONS in sources) {
                val unresolved = listOf(SyncOutcome.TIMETABLE, SyncOutcome.SUBSTITUTIONS).mapNotNull { source ->
                    db.syncStateDao().get(sourceKey(source))?.takeIf { it.status == "error" }?.let { saved ->
                        saved.message ?: SyncOutcome.errorMessage(mapOf(source to IOException("Poprzednia próba nie powiodła się.")))
                    }
                }.distinct()
                // Plan i zastępstwa nie udały się teraz oba - jedno zdanie ("planu i zastępstw") zamiast dwóch
                // prawie takich samych; zaległy błąd z wcześniejszej próby o innej przyczynie zostaje osobną linią.
                val bothNow = SyncOutcome.TIMETABLE in outcome.failures && SyncOutcome.SUBSTITUTIONS in outcome.failures
                val message = when {
                    unresolved.isEmpty() -> outcome.userError()
                    unresolved.size > 1 && bothNow -> SyncOutcome.errorMessage(outcome.failures) ?: SyncOutcome.joined(unresolved)
                    else -> SyncOutcome.joined(unresolved)
                }
                notificationsRepo.setLastSyncError(message)
            }
            if (SyncOutcome.freshDataLoaded(written)) notificationsRepo.setLastSyncAt(Instant.now())
            if (subsWritten || SyncOutcome.ANNOUNCEMENTS in outcome.succeeded) {
                notifyNew(classId, notify, substitutionsLoaded = subsWritten, noticesBefore = noticesBefore.takeIf { subsWritten })
            }
            return outcome
        } finally {
            withContext(NonCancellable) {
                // Przypomnienia: czekamy na ustawienie alarmu (proces workera może zaraz zniknąć).
                runCatchingCancellable { reminders.reschedule() }
                    .onFailure { Log.w(TAG, "Nie udało się przeliczyć przypomnień", it) }
                // Przebieg bez pobierania (nic nie było do sprawdzenia, np. w nocy) nie zmienia
                // danych - widżety mają własny harmonogram, więc nie przerysowujemy ich co 15 min.
                if (sources.isNotEmpty()) runCatchingCancellable { widgetUpdater.updateNow() }
                    .onFailure { Log.w(TAG, "Nie udało się odświeżyć widżetów", it) }
            }
        }
    }

    /** Wybór grupy, której nie ma już w nowym planie, wraca do "wszystkie grupy" (patrz [LessonGroups.staleSelections]). */
    private suspend fun dropStaleGroupChoices(classId: String) {
        val monday = LocalDate.now(AppClock.schoolZone).with(DayOfWeek.MONDAY)
        val lessons = timetableRepo.getLessonsOnce(classId, monday, monday.plusWeeks(5))
        if (lessons.isEmpty()) return
        for (subject in LessonGroups.staleSelections(lessons, settings.groupSelections(classId).first())) {
            Log.i(TAG, "Grupa zniknęła z planu - pokazuję wszystkie grupy")
            settings.setGroupSelection(classId, subject, null)
        }
    }

    /**
     * Powiadomienia o nowych zastępstwach i ogłoszeniach + zapis zbioru "widzianych".
     * Bez powiadomień, dopóki nie ma wiarygodnego punktu odniesienia: pierwsza synchronizacja
     * po instalacji / resecie (isInitialSyncDone, gotowość zbioru "widzianych" v2) i pierwsza
     * po zmianie klasy ([allowed] = false) tylko zapisują stan.
     */
    private suspend fun notifyNew(classId: String?, allowed: Boolean, substitutionsLoaded: Boolean,
        noticesBefore: Map<LocalDate, SchoolNotice>? = null) {
        // Blokada dzielona z pushami ogłoszeń FCM (ElektronFirebaseMessagingService) - bez duplikatów.
        notificationsRepo.withNotifyLock {
            // Wysyłka i zapis "widzianych" jako jeden krok: anulowanie pomiędzy (limit czasu pusha,
            // zmiana klasy) powtarzało przy następnym syncu dźwięk już pokazanych powiadomień.
            withContext(NonCancellable) {
                val initialDone = allowed && notificationsRepo.isInitialSyncDone() && notificationsRepo.isSeenStoreReady()
                val seenSubs = notificationsRepo.getSeenSubstitutionIds()
                val seenFingerprints = notificationsRepo.getSeenSubstitutionFingerprints()
                val seenAnns = notificationsRepo.getSeenAnnouncementIds()
                val previous = substitutionsRepo.pendingWithdrawals()
                val currentSubs = substitutionsRepo.getAllFrom(LocalDate.now(AppClock.schoolZone).minusDays(1))
                val currentAnns = announcementsRepo.getAll()
                if (initialDone) {
                    // Nowe zastępstwa i te, w których szkoła zmieniła same uwagi (np. "za ostatnią lekcję") -
                    // poprawka zastępuje poprzednie powiadomienie tej lekcji (ten sam znacznik).
                    val fresh = currentSubs.filterNot { SubstitutionNotice.isSeen(it, seenSubs) } +
                        SubstitutionNotice.changedNotes(currentSubs, seenSubs, seenFingerprints)
                    if (classId != null) {
                        val removed = SubstitutionChanges.withdrawn(previous, currentSubs, seenSubs)
                        substitutionNotifier.notifyWithdrawn(removed)
                        substitutionNotifier.notifyFresh(fresh, currentSubs)
                    }
                    val freshAnns = currentAnns.filter { it.id !in seenAnns }
                    if (settings.notificationsAnnouncements.first() && freshAnns.isNotEmpty()) {
                        freshAnns.take(5).forEach { sink.postAnnouncement(it) }
                    }
                }
                // Znane informacje szkoły są w bazie ([noticesBefore] tylko do pierwszego zapisu). Przy porównaniu z samym stanem
                // sprzed pobrania powiadomienie ginęło, gdy synchronizację przerwano po zapisaniu strony (zamknięcie aplikacji).
                if (substitutionsLoaded && classId != null && settings.selectedClassId.first() == classId) runCatchingCancellable {
                    if (timetableRepo.observeClasses().first().isEmpty()) return@runCatchingCancellable
                    val today = LocalDate.now(AppClock.schoolZone)
                    val current = substitutionsRepo.observeNotices(today).first()
                    val known = notificationsRepo.getSeenNotices(classId)?.mapValues { SchoolNotice(it.value) } ?: noticesBefore
                    if (known != null && initialDone && settings.notifyNotices.first()) SchoolNotices.toNotify(known, current, today)
                        .forEach { (day, notice) -> sink.postSchoolNotice(day, notice) }
                    // Informacja, która na chwilę zniknęła ze strony, jest znana do końca swojego dnia - po powrocie nie jest nowa.
                    fun texts(notices: Map<LocalDate, SchoolNotice>) =
                        notices.mapValues { SchoolNotices.comparable(it.value.text) }.filter { (day, text) -> !day.isBefore(today) && text.isNotEmpty() }
                    notificationsRepo.setSeenNotices(classId, texts(known.orEmpty()) + texts(current))
                }.onFailure { Log.w(TAG, "Nie udało się powiadomić o informacji szkoły", it) }
                notificationsRepo.setSeenSubstitutionIds(currentSubs.map { it.id }.toSet())
                notificationsRepo.setSeenSubstitutionFingerprints(
                    currentSubs.map(SubstitutionNotice::fingerprint).toSet())
                if (previous.isNotEmpty()) substitutionsRepo.acknowledgeWithdrawals()
                notificationsRepo.setSeenAnnouncementIds(currentAnns.map { it.id }.toSet())
                // Punkt odniesienia gotowy dopiero, gdy zastępstwa naprawdę się pobrały - inaczej
                // następna udana synchronizacja powiadomiłaby o wszystkich zastępstwach naraz.
                if (substitutionsLoaded) {
                    if (!notificationsRepo.isInitialSyncDone()) notificationsRepo.setInitialSyncDone()
                    if (!notificationsRepo.isSeenStoreReady()) notificationsRepo.markSeenStoreReady()
                }
            }
        }
    }

    companion object {
        private const val TAG = "SyncCoordinator"
        const val OPEN_SYNC_GAP_SECONDS = 120L

        /** Czy odświeżyć przy otwarciu: zastępstwa nigdy nie pobrane albo starsze niż [OPEN_SYNC_GAP_SECONDS]. */
        fun shouldSyncOnOpen(lastSubstitutions: Instant?, now: Instant): Boolean =
            lastSubstitutions == null || now.epochSecond - lastSubstitutions.epochSecond >= OPEN_SYNC_GAP_SECONDS ||
                now.isBefore(lastSubstitutions)
    }
}
