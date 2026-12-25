package pl.zse.bydgoszcz.elektron.domain.sync

import pl.zse.bydgoszcz.elektron.data.repository.SubstitutionsRepositoryImpl
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AnnouncementEntity
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonCellDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonGroupDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.testutil.clearAndAwait
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import pl.zse.bydgoszcz.elektron.data.local.SyncStateEntity
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsPage
import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.AppUpdate
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateRepository
import pl.zse.bydgoszcz.elektron.presentation.announcements.AnnouncementsViewModel
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardViewModel
import pl.zse.bydgoszcz.elektron.presentation.groups.GroupsViewModel
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import pl.zse.bydgoszcz.elektron.work.LessonReminderScheduler
import pl.zse.bydgoszcz.elektron.work.SubstitutionNotifier
import android.database.sqlite.SQLiteFullException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncCoordinatorTest {

    /** Plan: [blockedClass] czeka na [gate] (raz, jeśli [blockOnce]); zapisuje kolejność zdarzeń. */
    private inner class Timetable : TimetableSource {
        val calls = AtomicInteger()
        val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val started = CompletableDeferred<Unit>()
        @Volatile var gate: CompletableDeferred<Unit>? = null
        @Volatile var blockedClass: String? = null
        @Volatile var blockOnce = false
        @Volatile var error: Exception? = null

        /** Nazwa z tytułu strony planu (null - zwykła nazwa klasy). */
        @Volatile var planName: String? = null

        /** Lista klas po zmianie na stronie szkoły (null - zwykła). */
        @Volatile var sidebar: List<ClassListItemDto>? = null
        /** Błąd pobierania listy klas (null - lista się pobiera). */
        @Volatile var sidebarError: Exception? = null
        override suspend fun fetchSidebar() = sidebarError?.let { throw it } ?: (sidebar ?: listOf(
            ClassListItemDto("o3", ClassListItemDto.Kind.CLASS, "1D 1D PBŚ", "1D", "https://plan.zse.bydgoszcz.pl/plany/o3.html"),
            ClassListItemDto("o4", ClassListItemDto.Kind.CLASS, "1E 1E PBŚ", "1E", "https://plan.zse.bydgoszcz.pl/plany/o4.html")
        )) + (if (truncated) emptyList() else STAFF)

        /** Plik listy ucięty w trakcie eksportu: same klasy, bez nauczycieli i sal. */
        @Volatile var truncated = false
        /** Pełna lista ma też nauczycieli i sale (bez nich - plik ucięty). */
        val STAFF = listOf(
            ClassListItemDto("n99", ClassListItemDto.Kind.TEACHER, "Z.Zielony (Zz)", "Zz", "https://plan.zse.bydgoszcz.pl/plany/n1.html"),
            ClassListItemDto("s1", ClassListItemDto.Kind.ROOM, "105 Pracownia", "105", "https://plan.zse.bydgoszcz.pl/plany/s1.html"))

        override suspend fun fetchTimetable(classId: String): TimetableDto {
            calls.incrementAndGet()
            events += "start:$classId"
            val g = gate
            if (g != null && (blockedClass == null || blockedClass == classId)) {
                if (blockOnce) gate = null
                started.complete(Unit)
                try {
                    g.await()
                } catch (e: CancellationException) {
                    // Czy baza była jeszcze nietknięta, gdy przerwano tę pracę (reset czeka na koniec)?
                    events += "cancelled:$classId:znacznik=${withContext(NonCancellable) { db.announcementDao().count() }}"
                    throw e
                }
            }
            error?.let { throw it }
            val name = planName ?: if (classId == "o4") "1E 1E PBŚ" else "1D 1D PBŚ"
            return TimetableDto(classId, name, null, null, (1..5).map { day ->
                LessonCellDto(2, "08:55", "09:40", day, listOf(LessonGroupDto("mat", "Ch", null, "105", null, null, null)), null)
            })
        }
    }

    private class Subs : SubstitutionsSource {
        @Volatile var items: List<SubstitutionDto> = emptyList()
        @Volatile var error: Exception? = null
        /** Dni, z których "parser" nie odczytał wszystkich wierszy. */
        @Volatile var incomplete: Set<String> = emptySet()
        @Volatile var notices: Map<String, SchoolNotice> = emptyMap()
        /** Serwer odczytał już stronę, ale odpowiedź dochodzi dopiero po otwarciu bramki (raz). */
        @Volatile var gate: CompletableDeferred<Unit>? = null
        val read = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        override suspend fun fetchSubstitutions(): List<SubstitutionDto> { error?.let { throw it }; return items }
        override suspend fun fetchPage(): SubstitutionsPage {
            calls.incrementAndGet()
            val list = fetchSubstitutions()
            gate?.let { gate = null; read.complete(Unit); it.await() }
            return SubstitutionsPage(list.map { it.dateRaw }.toSet() + incomplete + notices.keys,
                list, incomplete, notices = notices)
        }
    }

    private class Anns : AnnouncementsSource {
        @Volatile var error: Exception? = null
        /** Kanał ogłoszeń odpowiada dopiero po otwarciu bramki (wolna strona szkoły). */
        @Volatile var gate: CompletableDeferred<Unit>? = null
        override suspend fun fetchNewsFeed(): List<RssItemDto> { gate?.await(); error?.let { throw it }; return emptyList() }
        override suspend fun fetchLatestFeed(): List<RssItemDto> { error?.let { throw it }; return emptyList() }
        override suspend fun fetchArticleHtml(url: String): String? = null
        override suspend fun fetchArchivePage(page: Int) = emptyList<ArchiveItemDto>()
        override suspend fun fetchArticleDate(url: String): Instant? = null
    }

    private class RecordingSink : NotificationSink {
        val withdrawals: MutableList<String> = Collections.synchronizedList(mutableListOf())
        override suspend fun postWithdrawal(sub: Substitution, end: LocalTime?) { withdrawals += sub.id }
        val substitutions: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val generic: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val notices: MutableList<String> = Collections.synchronizedList(mutableListOf())
        override suspend fun postSchoolNotice(date: LocalDate, notice: SchoolNotice) { notices += "$date:${notice.text}" }
        override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) { substitutions += sub.id }
        override suspend fun postAnnouncement(ann: Announcement) {}
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) { generic += "$title -> $deepLink" }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private val settings = FakeSettings(classId = "o3")
    private val timetable = Timetable()
    private val subs = Subs()
    private val anns = Anns()
    private val sink = RecordingSink()
    private lateinit var t: TestCoordinator
    private val coordinator get() = t.coordinator
    private val nextMonday = LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(1)
    private val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private fun sub(cls: String, teacher: String) =
        SubstitutionDto(nextMonday.format(fmt), teacher, 2, cls, null, "316", "X.Zastępca", null)

    private fun newCoordinator() = TestCoordinator(context, db, settings, timetable, subs, anns, sink)

    @Before fun setUp() {
        db = inMemoryDb()
        t = newCoordinator()
    }

    @After fun tearDown() = db.close()

    private suspend fun <T> eventually(read: suspend () -> T, ok: (T) -> Boolean): T = withTimeout(10_000) {
        var v = read()
        while (!ok(v)) { delay(20); v = read() }
        v
    }

    // --- Informacje szkoły ---

    @Test
    fun newAndChangedSchoolNoticesAreNotifiedOnce() = runBlocking<Unit> {
        settings.notifyNoticesFlow.value = true   // domyślnie wyłączone
        coordinator.sync(SyncRequest.full())   // punkt odniesienia - bez powiadomień
        val day = nextMonday.format(fmt)
        subs.notices = mapOf(day to SchoolNotice("Lekcje skrócone do 30 min"))
        coordinator.sync(SyncRequest.full())
        assertEquals(listOf("$nextMonday:Lekcje skrócone do 30 min"), sink.notices.toList())
        coordinator.sync(SyncRequest.full())
        assertEquals("bez zmian - bez powiadomienia", 1, sink.notices.size)
        subs.notices = mapOf(day to SchoolNotice("Lekcje skrócone do 30 min, apel o 12:00"))
        coordinator.sync(SyncRequest.full())
        assertEquals("$nextMonday:Lekcje skrócone do 30 min, apel o 12:00", sink.notices.last())
        settings.notifyNoticesFlow.value = false
        subs.notices = mapOf(day to SchoolNotice("Odwołany apel"))
        coordinator.sync(SyncRequest.full())
        assertEquals("wyłączone w ustawieniach", 2, sink.notices.size)
    }

    @Test
    fun noticeSavedByAnInterruptedSyncIsNotifiedByTheNextOne() = runBlocking<Unit> {
        settings.notifyNoticesFlow.value = true
        coordinator.sync(SyncRequest.full())
        // Strona zastępstw już zapisana, ogłoszenia jeszcze się pobierają - i ktoś zamyka albo obraca aplikację.
        subs.notices = mapOf(nextMonday.format(fmt) to SchoolNotice("Lekcje skrócone do 30 min"))
        anns.gate = CompletableDeferred()
        val opened = async { coordinator.sync(SyncRequest.full()) }
        eventually({ db.schoolNoticeDao().get(nextMonday.toEpochDay()) }) { it != null }
        opened.cancelAndJoin()
        eventually({ coordinator.isSyncing.first() }) { !it }
        assertTrue(sink.notices.isEmpty())
        repeat(2) { newCoordinator().coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS)) }
        assertEquals(listOf("$nextMonday:Lekcje skrócone do 30 min"), sink.notices.toList())
    }

    @Test
    fun noticesFoundAfterClassChangeAreNotNew() = runBlocking<Unit> {
        settings.notifyNoticesFlow.value = true
        subs.notices = mapOf(nextMonday.format(fmt) to SchoolNotice("Klasa 1E na wycieczce"))
        coordinator.sync(SyncRequest.full())
        // Pierwsza synchronizacja nowej klasy nie doszła do końca - następna nie traktuje zastanej informacji jak nowej.
        settings.classIdFlow.value = "o4"
        coordinator.sync(SyncRequest.full())
        assertTrue(sink.notices.toString(), sink.notices.isEmpty())
        subs.notices = mapOf(nextMonday.format(fmt) to SchoolNotice("Klasa 1E na wycieczce od 9:00"))
        coordinator.sync(SyncRequest.full())
        assertEquals(1, sink.notices.size)
    }

    // --- Push w trakcie synchronizacji ---

    /**
     * Push o nowym zastępstwie, gdy aplikacja akurat pobiera stronę: tamto pobieranie mogło odczytać ją przed zmianą.
     * Dawniej push dołączał do niego i zastępstwo pojawiało się dopiero przy następnym cyklicznym sprawdzeniu.
     */
    @Test
    fun pushDuringASyncThatHasAlreadyReadThePageDownloadsItAgain() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val before = subs.calls.get()
        val gate = CompletableDeferred<Unit>()
        subs.gate = gate
        val refresh = async { coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS)) }
        subs.read.await()
        subs.items = listOf(sub("1D", "J.Kowalski"))   // szkoła zmienia stronę, watcher wysyła push o każdym wpisie
        val pushes = List(3) { async { coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS), pushSignal = true) } }
        delay(200)
        assertEquals("trwa jeszcze poprzednie pobieranie", before + 1, subs.calls.get())
        gate.complete(Unit)
        refresh.await()
        pushes.forEach { assertTrue(SyncOutcome.SUBSTITUTIONS in it.await().succeeded) }
        assertEquals(1, sink.substitutions.size)
        assertEquals("kilka pushy to jedno dodatkowe pobranie", before + 2, subs.calls.get())
    }

    /** Zwykłe odświeżenie nadal dołącza do trwającego pobierania zamiast pobierać stronę drugi raz. */
    @Test
    fun ordinaryRefreshStillJoinsTheRunningSync() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val before = subs.calls.get()
        val gate = CompletableDeferred<Unit>()
        subs.gate = gate
        val first = async { coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS)) }
        subs.read.await()
        val second = async { coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS)) }
        delay(200)
        gate.complete(Unit)
        assertSame(first.await(), second.await())
        assertEquals(before + 1, subs.calls.get())
    }

    // --- Nowy rok szkolny ---

    private fun list(vararg classes: Pair<String, String>) = classes.map { (id, short) ->
        ClassListItemDto(id, ClassListItemDto.Kind.CLASS, "$short $short PBŚ", short, "https://plan.zse.bydgoszcz.pl/plany/$id.html") }

    @Test
    fun backgroundPlanOfAnotherClassIsNotSavedWhileTheClassListIsFresh() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val lessonsBefore = db.lessonDao().classIds()
        // Lista klas świeża (< 24 h), plan już do pobrania (> 6 h): w żądaniu w tle nie ma listy klas.
        val old = Instant.now().epochSecond - 7 * 60 * 60
        db.syncStateDao().upsert(SyncStateEntity("source_${SyncOutcome.TIMETABLE}_o3", old, "ok", null))
        timetable.planName = "3D 3D PBŚ"
        timetable.sidebar = list("o3" to "3D", "o4" to "1E", "o5" to "2D")
        coordinator.sync(SyncRequest.full(background = true))
        assertNull(settings.classIdFlow.value)
        assertEquals("1D", settings.classListChangedFlow.value)
        assertEquals(listOf("Wybierz klasę ponownie -> dashboard"), sink.generic.toList())
        assertTrue(lessonsBefore.isNotEmpty())
        assertTrue(db.lessonDao().classIds().isEmpty())
    }

    @Test
    fun restoredSettingsWithEmptyDatabaseAskForTheClassWhenItsIdIsTakenByAnother() = runBlocking<Unit> {
        // Kopia zapasowa: ustawienia wracają, baza nie.
        settings.classNameFlow.value = "3D"
        timetable.sidebar = list("o3" to "1D", "o4" to "1E", "o5" to "2D")
        coordinator.sync(SyncRequest.full(background = true))
        assertNull(settings.classIdFlow.value)
        assertEquals("3D", settings.classListChangedFlow.value)
        assertTrue(db.lessonDao().classIds().isEmpty())
    }

    @Test
    fun syncOfTheSameClassKeepsItAndRemembersItsName() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        coordinator.sync(SyncRequest.full(background = true))
        coordinator.sync(SyncRequest.full())
        assertEquals("o3", settings.classIdFlow.value)
        assertNull(settings.classListChangedFlow.value)
        assertEquals("1D", settings.classNameFlow.value)
    }

    @Test
    fun oddPlanTitleWithoutClassListChangeStillSavesThePlan() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val old = Instant.now().epochSecond - 7 * 60 * 60
        db.syncStateDao().upsert(SyncStateEntity("source_${SyncOutcome.TIMETABLE}_o3", old, "ok", null))
        timetable.planName = "Plan zmieniony"
        val outcome = coordinator.sync(SyncRequest.full(background = true))
        assertEquals("o3", settings.classIdFlow.value)
        assertTrue(SyncOutcome.TIMETABLE in outcome.succeeded)
    }

    /** Nowy układ strony planu: w tle ponowna próba najwyżej co godzinę, ręczne odświeżenie od razu. */
    @Test
    fun changedPageLayoutIsRetriedHourlyInBackground() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val old = Instant.now().epochSecond - 7 * 60 * 60
        db.syncStateDao().upsert(SyncStateEntity("source_${SyncOutcome.TIMETABLE}_o3", old, "ok", null))
        timetable.error = SchoolPageChangedException("plan lekcji")
        val before = timetable.calls.get()
        coordinator.sync(SyncRequest.full(background = true))
        assertEquals(before + 1, timetable.calls.get())
        coordinator.sync(SyncRequest.full(background = true))
        assertEquals("w tle bez ponownego pobierania przez godzinę", before + 1, timetable.calls.get())
        coordinator.sync(SyncRequest.full())
        assertEquals(before + 2, timetable.calls.get())
    }

    /** Ucięta lista (bez nauczycieli i sal) bez wybranej klasy: klasa i plan zostają, lista liczy się jako nieudana. */
    @Test
    fun truncatedClassListDoesNotDeselectTheClass() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        timetable.truncated = true
        timetable.sidebar = list("o4" to "1E", "o5" to "2D", "o6" to "3A")
        val outcome = coordinator.sync(SyncRequest.full())
        assertEquals("o3", settings.classIdFlow.value)
        assertNull(settings.classListChangedFlow.value)
        assertTrue(sink.generic.isEmpty())
        assertTrue(SyncOutcome.SIDEBAR in outcome.failures)
        assertEquals(listOf("o3"), db.lessonDao().classIds())
    }

    /** Lista zmieniła nazwę klasy w bazie, ale synchronizację przerwano: o zmianie decyduje nazwa z ustawień. */
    @Test
    fun renumberingIsDetectedAfterAnInterruptedSync() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        // Ustawienia pamiętają 3D, baza ma już nową nazwę "1D" z przerwanej synchronizacji listy.
        settings.classNameFlow.value = "3D"
        timetable.sidebar = list("o3" to "1D", "o4" to "1E", "o5" to "2D")
        coordinator.sync(SyncRequest.full())
        assertNull(settings.classIdFlow.value)
        assertEquals("3D", settings.classListChangedFlow.value)
    }

    /** Plan innej klasy, a lista klas w tym samym żądaniu się nie pobrała: bez zapisu, bo nic nie potwierdza klasy. */
    @Test
    fun planOfAnotherClassIsNotSavedWhenTheClassListFetchFails() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val callsBefore = timetable.calls.get()
        timetable.planName = "3D 3D PBŚ"
        timetable.sidebarError = IOException("timeout")
        val outcome = coordinator.sync(SyncRequest.full())
        assertEquals("bez ponownego pobrania planu bez sprawdzenia klasy", callsBefore + 1, timetable.calls.get())
        assertTrue(SyncOutcome.TIMETABLE in outcome.failures)
        assertTrue(SyncOutcome.SIDEBAR in outcome.failures)
        assertEquals("o3", settings.classIdFlow.value)
    }

    @Test
    fun renumberedClassListAsksForTheClassInsteadOfFetchingAnotherClassPlan() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        val callsBefore = timetable.calls.get()
        // Identyfikator "o3" ma teraz inna klasa (3A), a 1D zniknęła z listy.
        timetable.sidebar = listOf(
            ClassListItemDto("o3", ClassListItemDto.Kind.CLASS, "3A 3A Technik", "3A", "https://plan.zse.bydgoszcz.pl/plany/o3.html"),
            ClassListItemDto("o4", ClassListItemDto.Kind.CLASS, "1E 1E PBŚ", "1E", "https://plan.zse.bydgoszcz.pl/plany/o4.html"),
            ClassListItemDto("o5", ClassListItemDto.Kind.CLASS, "2D 2D PBŚ", "2D", "https://plan.zse.bydgoszcz.pl/plany/o5.html"))
        coordinator.sync(SyncRequest.full())
        assertEquals(callsBefore, timetable.calls.get())
        assertNull(settings.classIdFlow.value)
        assertEquals("1D", settings.classListChangedFlow.value)
        // Dotknięcie otwiera aplikację (dawniej powiadomienie bez ekranu docelowego).
        assertEquals(listOf("Wybierz klasę ponownie -> dashboard"), sink.generic.toList())
        assertTrue(db.lessonDao().classIds().isEmpty())
        // Ponowny wybór klasy kasuje komunikat.
        coordinator.selectClass("o5")
        withTimeout(10_000) { settings.classListChangedFlow.first { it == null } }
        assertEquals("o5", settings.classIdFlow.value)
    }

    // --- Wspólna praca ---

    @Test
    fun twoParallelCallsWithSameRequestDoOneFetch() = runBlocking<Unit> {
        timetable.gate = CompletableDeferred()
        val a = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        withTimeout(10_000) { timetable.started.await() }
        val b = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        delay(200)
        timetable.gate!!.complete(Unit)
        val ra = withTimeout(10_000) { a.await() }
        val rb = withTimeout(10_000) { b.await() }
        assertEquals(1, timetable.calls.get())
        assertSame(ra, rb)
        assertTrue(SyncOutcome.TIMETABLE in ra.succeeded)
    }

    @Test
    fun differentPlanDateIsSeparateWork() = runBlocking<Unit> {
        val thisWeek = SyncRequest.of(SyncOutcome.TIMETABLE)
        val nextWeek = SyncRequest.of(SyncOutcome.TIMETABLE, anchorDate = LocalDate.now().plusWeeks(1))
        timetable.gate = CompletableDeferred()
        val a = async(Dispatchers.Default) { coordinator.sync(thisWeek) }
        withTimeout(10_000) { timetable.started.await() }
        val b = async(Dispatchers.Default) { coordinator.sync(nextWeek) }
        delay(200)
        timetable.gate!!.complete(Unit)
        withTimeout(10_000) { a.await(); b.await() }
        assertEquals(2, timetable.calls.get())
    }

    @Test
    fun cancelledCallerDoesNotCancelWorkOthersWaitFor() = runBlocking<Unit> {
        timetable.gate = CompletableDeferred()
        val a = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        withTimeout(10_000) { timetable.started.await() }
        val b = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        delay(200)
        a.cancelAndJoin()                                    // np. zamknięty ekran
        timetable.gate!!.complete(Unit)
        val rb = withTimeout(10_000) { b.await() }
        assertTrue(SyncOutcome.TIMETABLE in rb.succeeded)
        assertEquals(1, timetable.calls.get())
        assertTrue(timetable.events.none { it.startsWith("cancelled") })
    }

    @Test
    fun lastWaiterLeavingCancelsWorkAndClearsSyncingFlag() = runBlocking<Unit> {
        timetable.gate = CompletableDeferred()
        val a = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        withTimeout(10_000) { timetable.started.await() }
        assertTrue(coordinator.isSyncing.first())
        a.cancelAndJoin()                                    // np. zatrzymany worker
        eventually({ timetable.events.toList() }) { ev -> ev.any { it.startsWith("cancelled:o3") } }
        eventually<Boolean>({ coordinator.isSyncing.first() }) { !it }
        assertTrue(a.isCancelled)
    }

    @Test
    fun classChangeInterruptsWaitersWithoutCancellation() = runBlocking<Unit> {
        timetable.gate = CompletableDeferred()
        timetable.blockedClass = "o3"
        val a = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        withTimeout(10_000) { timetable.started.await() }
        coordinator.selectClass("o4")
        // Wołający (np. SyncWorker) dostaje "przerwano", a nie CancellationException.
        val ra = withTimeout(10_000) { a.await() }
        assertTrue(ra.interrupted)
        eventually({ t.notificationsRepo.observeLoadedResources().first() }) { SyncOutcome.TIMETABLE in it }
        assertEquals("o4", settings.classIdFlow.value)
        val ev = timetable.events.toList()
        val cancelled = ev.indexOfFirst { it.startsWith("cancelled:o3") }
        assertTrue(ev.toString(), cancelled >= 0 && cancelled < ev.indexOf("start:o4"))
    }

    @Test
    fun resetWaitsForRunningWorkBeforeClearingDatabase() = runBlocking<Unit> {
        db.announcementDao().upsertAll(listOf(AnnouncementEntity(
            id = "znacznik", title = "x", url = "https://zse/x", publishedAtEpochSeconds = Instant.now().epochSecond,
            excerpt = null, coverImageUrl = null, fullHtml = null, isRead = false, source = "RSS_NEWS"
        )))
        timetable.gate = CompletableDeferred()
        timetable.blockOnce = true
        val a = async(Dispatchers.Default) { coordinator.sync(SyncRequest.full()) }
        withTimeout(10_000) { timetable.started.await() }
        coordinator.resetCacheAndResync("o3")
        assertTrue(withTimeout(10_000) { a.await() }.interrupted)
        eventually({ timetable.events.toList() }) { ev -> ev.count { it == "start:o3" } == 2 }
        // Przerwana praca zakończyła się, gdy baza była jeszcze cała - czyszczenie poszło później.
        assertTrue(timetable.events.toString(), "cancelled:o3:znacznik=1" in timetable.events)
        eventually({ t.notificationsRepo.observeLoadedResources().first() }) { SyncOutcome.TIMETABLE in it }
        assertEquals(0, db.announcementDao().count())
    }

    @Test fun cacheResetKeepsFavoriteAndOfflineArticle() = runBlocking<Unit> {
        val favorite = AnnouncementEntity("favorite", "Ważne", "https://zse/favorite", Instant.now().epochSecond,
            null, null, "<p>Zapisana treść</p>", false, "RSS_NEWS", isFavorite = true)
        db.announcementDao().upsertAll(listOf(favorite, favorite.copy(id = "ordinary", isFavorite = false)))
        coordinator.resetCacheAndResync("o3")
        eventually({ t.notificationsRepo.observeLoadedResources().first() }) { SyncOutcome.TIMETABLE in it }
        assertEquals(favorite, db.announcementDao().getById("favorite"))
        assertNull(db.announcementDao().getById("ordinary"))
    }

    // --- Wspólne kroki po synchronizacji ---

    @Test
    fun failedSourceDoesNotBlockOthers() = runBlocking<Unit> {
        subs.error = IOException("Zastępstwa: HTTP 503 dla x")
        val r = coordinator.sync(SyncRequest.full())
        assertTrue(SyncOutcome.SUBSTITUTIONS in r.failures)
        assertTrue(r.succeeded.containsAll(listOf(SyncOutcome.TIMETABLE, SyncOutcome.SIDEBAR, SyncOutcome.ANNOUNCEMENTS)))
        assertNotNull(t.notificationsRepo.getLastSyncAt())                     // plan się pobrał
        assertNotNull(t.notificationsRepo.observeLastSyncError().first())      // komunikat o zastępstwach
    }

    @Test
    fun onlyTimetableOrSubstitutionsSetLastSync() = runBlocking<Unit> {
        timetable.error = IOException("Plan lekcji: HTTP 503")
        subs.error = IOException("Zastępstwa: HTTP 503")
        val r = coordinator.sync(SyncRequest.full())
        assertTrue(r.succeeded.containsAll(listOf(SyncOutcome.SIDEBAR, SyncOutcome.ANNOUNCEMENTS)))
        assertNull(t.notificationsRepo.getLastSyncAt())
        timetable.error = null
        coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
        assertNotNull(t.notificationsRepo.getLastSyncAt())
    }

    @Test
    fun announcementsOnlyRefreshKeepsPlanError() = runBlocking<Unit> {
        timetable.error = IOException("Plan lekcji: HTTP 503")
        coordinator.sync(SyncRequest.full())
        val error = t.notificationsRepo.observeLastSyncError().first()
        assertNotNull(error)
        coordinator.sync(SyncRequest.of(SyncOutcome.ANNOUNCEMENTS))
        assertEquals(error, t.notificationsRepo.observeLastSyncError().first())
    }

    // --- Powiadomienia: pierwsza synchronizacja (instalacja, zmiana klasy, reset) bez powiadomień ---

    @Test
    fun incompleteSubstitutionsPageStillNotifiesAndDoesNotRetry() = runBlocking<Unit> {
        // Jeden nieczytelny wiersz na stronie: zapisane wpisy mają działać jak zwykłe pobranie.
        subs.incomplete = setOf(nextMonday.format(fmt))
        subs.items = listOf(sub("1D", "A"))
        val first = coordinator.sync(SyncRequest.full())
        assertTrue(first.failures[SyncOutcome.SUBSTITUTIONS] is IncompleteSchoolDataException)
        assertTrue("pierwsza synchronizacja po instalacji", sink.substitutions.isEmpty())
        assertTrue(t.notificationsRepo.isInitialSyncDone())

        subs.items = listOf(sub("1D", "A"), sub("1D", "B"))
        val pushLike = coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals("nowe zastępstwo mimo niepełnej strony", 1, sink.substitutions.size)
        assertFalse("ta sama strona nie jest pobierana ponownie", pushLike.shouldRetry)
    }

    @Test
    fun firstSyncAfterInstallClassChangeAndResetDoesNotNotify() = runBlocking<Unit> {
        subs.items = listOf(sub("1D", "A"))
        coordinator.sync(SyncRequest.full())
        assertTrue("pierwsza synchronizacja po instalacji", sink.substitutions.isEmpty())

        subs.items = listOf(sub("1D", "A"), sub("1D", "B"))
        coordinator.sync(SyncRequest.full())
        assertEquals(1, sink.substitutions.size)                         // zwykła: nowe B

        subs.items = subs.items + sub("1E", "C")                        // nowe dla klasy 1E
        coordinator.selectClass("o4")
        eventually({ t.notificationsRepo.observeLoadedResources().first() }) { SyncOutcome.TIMETABLE in it }
        eventually<Boolean>({ coordinator.isSyncing.first() }) { !it }
        assertEquals("pierwsza po zmianie klasy", 1, sink.substitutions.size)

        subs.items = subs.items + sub("1E", "D")
        coordinator.sync(SyncRequest.full())
        assertEquals(2, sink.substitutions.size)                         // zwykła: nowe D

        subs.items = subs.items + sub("1E", "E")
        coordinator.resetCacheAndResync("o4")
        eventually({ t.notificationsRepo.observeLoadedResources().first() }) { SyncOutcome.TIMETABLE in it }
        eventually<Boolean>({ coordinator.isSyncing.first() }) { !it }
        assertEquals("pierwsza po resecie", 2, sink.substitutions.size)
    }

    /** Aktualizacja z 1.1.0: tamta wersja zapisała znany wpis bez klasy z ID bez przedmiotu. */
    @Test
    fun entryWithoutClassKnownToVersion110IsNotNotifiedAgainAfterTheUpdate() = runBlocking<Unit> {
        settings.notifyUnassigned.value = true
        val known = SubstitutionDto(nextMonday.format(fmt), "Anna Nowak", 2, "", null, "Zajęcia Świetlicowe", null, null, "Wychowanie fizyczne")
        subs.items = listOf(known)
        coordinator.sync(SyncRequest.full())
        t.notificationsRepo.setSeenSubstitutionIds(setOf("${nextMonday.toEpochDay()}|Anna Nowak|2||0|30a79f25"))

        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals("wpis znany starej wersji", emptyList<String>(), sink.substitutions.toList())

        subs.items = listOf(known, known.copy(lessonNumber = 3))
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals("nowy wpis bez klasy", 1, sink.substitutions.size)
        assertTrue(sink.substitutions.single().contains("|Anna Nowak|3||0|"))
    }

    // --- Flaga "pierwsza synchronizacja po zmianie klasy" ---

    @Test
    fun initialSyncPendingSurvivesProcessRestartAfterReset() = runBlocking<Unit> {
        coordinator.sync(SyncRequest.full())
        assertFalse(coordinator.initialSyncPending.first())
        val gate = CompletableDeferred<Unit>()
        timetable.gate = gate
        timetable.blockOnce = true
        coordinator.resetCacheAndResync("o3")                            // baza czyszczona, plan czeka
        withTimeout(10_000) { timetable.started.await() }
        // "Restart procesu": nowy koordynator (pusta pamięć) na tej samej bazie i ustawieniach.
        val afterRestart = newCoordinator().coordinator
        assertTrue(afterRestart.initialSyncPending.first())
        gate.complete(Unit)
        eventually<Boolean>({ afterRestart.initialSyncPending.first() }) { !it }
    }

    @Test
    fun failedFirstSyncEndsPendingSoGroupsCanOfferRetry() = runBlocking<Unit> {
        timetable.error = IOException("Plan lekcji: HTTP 503")
        coordinator.selectClass("o4")
        eventually({ t.notificationsRepo.observeLastSyncError().first() }) { it != null }
        eventually<Boolean>({ coordinator.initialSyncPending.first() }) { !it }
    }

    @Test fun backgroundSkipsFreshTimetableButManualRefreshDoesNot() = runTest {
        coordinator.sync(SyncRequest.full())
        val calls = timetable.calls.get()
        val background = coordinator.sync(SyncRequest.full(background = true))
        assertEquals(calls, timetable.calls.get())
        assertEquals(setOf(SyncOutcome.SUBSTITUTIONS), background.succeeded)
        coordinator.sync(SyncRequest.full())
        assertEquals(calls + 1, timetable.calls.get())
    }

    @Test fun failingAnnouncementsWaitForTheirIntervalInBackgroundRuns() = runTest {
        coordinator.sync(SyncRequest.full())
        anns.error = IOException("RSS nieczytelny")
        assertTrue(SyncOutcome.ANNOUNCEMENTS in coordinator.sync(SyncRequest.of(SyncOutcome.ANNOUNCEMENTS)).failures.keys)
        // Następny przebieg w tle nie pyta znów o ten sam zepsuty kanał (zastępstwa - jak zawsze).
        val background = coordinator.sync(SyncRequest.full(background = true))
        assertFalse(SyncOutcome.ANNOUNCEMENTS in background.failures.keys)
        assertEquals(setOf(SyncOutcome.SUBSTITUTIONS), background.succeeded)
    }

    @Test fun nightBackgroundRunSkipsRecentlyCheckedSourcesButManualRefreshDoesNot() = runTest {
        coordinator.sync(SyncRequest.full())
        coordinator.localTime = { LocalTime.of(23, 30) }
        val night = coordinator.sync(SyncRequest.full(background = true))
        assertEquals(emptySet<String>(), night.succeeded)
        assertTrue(night.failures.isEmpty())
        val manual = coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals(setOf(SyncOutcome.SUBSTITUTIONS), manual.succeeded)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun loadMoreIsGuardedBeforeDatabaseCountReturns() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        var requests = 0
        val repository = object : AnnouncementsRepository by t.announcementsRepo {
            override suspend fun count(): Int { gate.await(); return 0 }
            override suspend fun loadOlder(): Result<AnnouncementsRepository.OlderResult> {
                requests++
                return Result.success(AnnouncementsRepository.OlderResult(1, false))
            }
        }
        val vm = AnnouncementsViewModel(repository, coordinator)
        val store = ViewModelStore()
        store.put("test", vm)
        try {
            vm.loadMore()
            runCurrent()
            vm.loadMore()
            gate.complete(Unit)
            runCurrent()
            assertEquals(1, requests)
        } finally {
            store.clearAndAwait(vm)
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun favoritesFilterSearchAndPagingStayOffline() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val favorite = AnnouncementEntity("fav", "Zażółć ważne", "https://zse/fav", Instant.now().epochSecond,
            "Zapisane", null, "<p>Treść</p>", false, "RSS_NEWS", isFavorite = true)
        db.announcementDao().upsertAll((1..11).map { favorite.copy(id = "fav$it") } + favorite.copy(id = "other", isFavorite = false))
        val repository = object : AnnouncementsRepository by t.announcementsRepo {
            override suspend fun loadOlder() = error("Ulubione nie mogą pobierać archiwum")
        }
        val vm = AnnouncementsViewModel(repository, coordinator)
        val store = ViewModelStore()
        store.put("favorites", vm)
        try {
            withTimeout(10_000) { vm.state.first { it.ready } }
            vm.setFavoritesOnly(true)
            val first = withTimeout(10_000) { vm.state.first { it.favoritesOnly } }
            assertEquals(10, first.items.size)
            assertEquals(11, first.favoriteCount)
            assertTrue(first.items.all { it.isFavorite })
            vm.loadMore()
            withTimeout(10_000) { vm.state.first { it.items.size == 11 } }
            vm.setQuery("zazolc")
            val searching = withTimeout(10_000) { vm.state.first { it.query == "zazolc" } }
            assertEquals(11, searching.items.size)
            assertFalse(searching.hasMore)
            // Wyszukiwanie ukrywa część zakładek; czyszczenie musi nadal objąć wszystkie.
            vm.setQuery("brak wyniku")
            val hidden = withTimeout(10_000) { vm.state.first { it.query == "brak wyniku" } }
            assertTrue(hidden.items.isEmpty())
            assertEquals(11, hidden.favoriteCount)
            vm.clearFavorites()
            withTimeout(10_000) { vm.state.first { it.favoriteCount == 0 } }
            assertEquals(12, db.announcementDao().count())
            assertEquals("<p>Treść</p>", db.announcementDao().getById("fav1")!!.fullHtml)
            // Room może wyemitować nową listę przed powrotem z clearFavorites().
            val message = withTimeout(10_000) { vm.message.first { it != null } }
            assertTrue(message!!.contains("Usunięto wszystkie zakładki (11)"))
            vm.consumeMessage("stary komunikat")
            assertEquals(message, vm.message.value)
            vm.consumeMessage(message)
            assertNull(vm.message.value)
        } finally { store.clearAndAwait(vm); Dispatchers.resetMain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun favoritesPagingDoesNotWaitForArchiveAndDoesNotShowItsError() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val favorite = AnnouncementEntity("fav", "Ogłoszenie", "https://zse/fav", Instant.now().epochSecond,
            null, null, null, false, "RSS_NEWS", isFavorite = true)
        db.announcementDao().upsertAll((1..11).map { favorite.copy(id = "fav$it") })
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val repository = object : AnnouncementsRepository by t.announcementsRepo {
            override suspend fun count(): Int = 0
            override suspend fun loadOlder(): Result<AnnouncementsRepository.OlderResult> {
                started.complete(Unit)
                gate.await()
                return Result.failure(IOException("offline"))
            }
        }
        val vm = AnnouncementsViewModel(repository, coordinator)
        val store = ViewModelStore()
        store.put("paging", vm)
        try {
            withTimeout(10_000) { vm.state.first { it.ready } }
            vm.loadMore()
            withTimeout(10_000) { started.await() }
            vm.setFavoritesOnly(true)
            val favorites = withTimeout(10_000) { vm.state.first { it.favoritesOnly } }
            assertFalse(favorites.isLoadingMore)
            assertFalse(favorites.isInitialLoading)
            vm.loadMore()
            withTimeout(10_000) { vm.state.first { it.items.size == 11 } }
            gate.complete(Unit)
            withTimeout(10_000) {
                while (vm.state.value.loadMoreError || vm.state.value.isLoadingMore) delay(10)
            }
            vm.setFavoritesOnly(false)
            val all = withTimeout(10_000) { vm.state.first { !it.favoritesOnly && it.loadMoreError } }
            assertEquals(10, all.items.size)
            // Pierwsza emisja po zmianie filtra też ma mieć właściwy limit.
            withTimeout(10_000) {
                repeat(20) {
                    vm.setFavoritesOnly(true)
                    assertEquals(10, vm.state.first { it.favoritesOnly }.items.size)
                    vm.loadMore()
                    vm.state.first { it.favoritesOnly && it.items.size == 11 }
                    vm.setFavoritesOnly(false)
                    assertEquals(10, vm.state.first { !it.favoritesOnly }.items.size)
                }
            }
        } finally { gate.complete(Unit); store.clearAndAwait(vm); Dispatchers.resetMain() }
    }

    @Test fun backgroundRetriesFailedManualRefreshDespiteRecentSuccess() = runBlocking {
        coordinator.sync(SyncRequest.full())
        timetable.error = IOException("offline")
        coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
        val before = timetable.calls.get()
        timetable.error = null
        coordinator.sync(SyncRequest.full(background = true))
        assertEquals(before + 1, timetable.calls.get())
    }

    @Test fun missingLoadedMarkerOverridesBackgroundInterval() = runBlocking {
        coordinator.sync(SyncRequest.full())
        val before = timetable.calls.get()
        t.notificationsRepo.clearLoaded()
        coordinator.sync(SyncRequest.full(background = true))
        assertEquals(before + 1, timetable.calls.get())
        assertTrue(SyncOutcome.TIMETABLE in t.notificationsRepo.observeLoadedResources().first())
    }
    @Test fun refreshingSubstitutionsDoesNotClearTimetableFailure() = runBlocking<Unit> {
        timetable.error = IOException("Plan: HTTP 503")
        coordinator.sync(SyncRequest.full())
        val error = t.notificationsRepo.observeLastSyncError().first()
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals(error, t.notificationsRepo.observeLastSyncError().first())
        timetable.error = null
        coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
        assertNull(t.notificationsRepo.observeLastSyncError().first())
    }
    @Test fun refreshingTimetableDoesNotClearSubstitutionFailure() = runBlocking<Unit> {
        subs.error = IOException("Zastępstwa: HTTP 503")
        coordinator.sync(SyncRequest.full())
        val error = t.notificationsRepo.observeLastSyncError().first()
        coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
        assertEquals(error, t.notificationsRepo.observeLastSyncError().first())
        subs.error = null
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertNull(t.notificationsRepo.observeLastSyncError().first())
    }

    /** Bez internetu plan i zastępstwa padają razem - jedno zdanie zamiast dwóch prawie takich samych. */
    @Test fun planAndSubstitutionsFailingTogetherGiveOneSentence() = runBlocking<Unit> {
        timetable.error = IOException("offline")
        subs.error = IOException("offline")
        coordinator.sync(SyncRequest.full())
        val error = t.notificationsRepo.observeLastSyncError().first()!!
        assertTrue(error, error.startsWith("Nie udało się odświeżyć planu i zastępstw."))
        assertFalse(error, "\n" in error)
    }

    /** Plan nie udał się wcześniej, teraz bez internetu sprawdzane są same zastępstwa. */
    @Test fun sameFailureOfPlanAndSubstitutionsInSeparateSyncsGivesOneSentence() = runBlocking<Unit> {
        timetable.error = IOException("offline")
        coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
        subs.error = IOException("offline")
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals("Nie udało się odświeżyć planu i zastępstw. ${SyncErrors.OFFLINE}", t.notificationsRepo.observeLastSyncError().first())
        subs.error = IOException("Zastępstwa: HTTP 503")
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals("Nie udało się odświeżyć planu lekcji. ${SyncErrors.OFFLINE}\nNie udało się odświeżyć zastępstw. ${SyncErrors.SERVER}",
            t.notificationsRepo.observeLastSyncError().first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun dashboardStopsLoadingAfterFailedInitialSync() = runBlocking<Unit> {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val updates = object : UpdateRepository {
            override val availableUpdate = flowOf<AppUpdate?>(null)
            override suspend fun check(force: Boolean) = Result.success<AppUpdate?>(null)
            override suspend fun dismiss(versionName: String) = Unit
        }
        val vm = DashboardViewModel(settings, t.substitutionsRepo,
            t.announcementsRepo, t.notificationsRepo, t.timetableRepo, updates, coordinator)
        val owner = ViewModelStore().apply { put("dashboard", vm) }
        try {
            timetable.error = IOException("Offline")
            subs.error = IOException("Offline")
            anns.error = IOException("Offline")
            coordinator.sync(SyncRequest.full())
            val state = withTimeout(10_000) { vm.state.first { it.ready && !it.isSyncing && it.lastSyncError != null } }
            assertFalse(state.loadingTimetable)
            assertFalse(state.loadingSubs)
            assertFalse(state.loadingAnns)
        } finally { owner.clearAndAwait(vm); Dispatchers.resetMain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun failedGroupSaveKeepsDraftAndDoesNotCloseEditor() = runBlocking<Unit> {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        var attempted: Map<String, String?>? = null
        val failedSettings = object : SettingsRepository by settings {
            override suspend fun saveGroupChoices(classId: String, changes: Map<String, String?>) {
                attempted = changes.toMap()
                throw IOException("ENOSPC")
            }
        }
        val vm = GroupsViewModel(failedSettings, t.timetableRepo,
            t.notificationsRepo, coordinator, WidgetUpdater(context), SavedStateHandle())
        val owner = ViewModelStore().apply { put("groups", vm) }
        var closed = false
        try {
            vm.state.first { it.ready }
            vm.setChoice("ang", "1/2"); vm.setChoice("wf", "2/2")
            vm.finish { closed = true }
            withTimeout(10_000) { vm.saveError.first { it != null } }
            val expected = mapOf("ang" to "1/2", "wf" to "2/2")
            assertEquals(expected, attempted)
            // Pierwszy wybór już ustawia hasChanges. Czekamy na emisję po obu wyborach.
            val state = withTimeout(10_000) { vm.state.first { it.selections.size == 2 } }
            assertTrue(state.hasChanges)
            assertFalse(closed)
            assertEquals(expected, state.selections)
        } finally { owner.clearAndAwait(vm); Dispatchers.resetMain() }
    }

    @Test fun failedRefreshKeepsTimeOfLastSuccessfulSourceRead() = runBlocking {
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        val success = coordinator.observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).first()
        assertNotNull(success)
        subs.error = IOException("offline")
        val result = coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertTrue(SyncOutcome.SUBSTITUTIONS in result.failures)
        assertEquals(success, coordinator.observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).first())
        assertNotNull(coordinator.observeSourceError(SyncOutcome.SUBSTITUTIONS).first())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun groupDraftSurvivesRecreationButDoesNotLeakIntoAnotherClass() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val owner = ViewModelStore()
        val handle = SavedStateHandle()
        val created = mutableListOf<ViewModel>()
        try {
            fun vm(saved: SavedStateHandle) = GroupsViewModel(
                settings, t.timetableRepo, t.notificationsRepo, coordinator, WidgetUpdater(context), saved)
                .also { created += it }
            val first = vm(handle); owner.put("first", first)
            first.state.first { it.ready }; first.startEditing("o3"); first.setChoice("ang", "1/2")
            first.state.first { it.selections["ang"] == "1/2" }
            val restored = vm(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
            owner.put("restored", restored)
            restored.startEditing("o3")
            assertEquals("1/2", restored.state.first { it.ready }.selections["ang"])
            settings.setSelectedClassId("o4")
            val switched = withTimeout(10_000) { restored.state.first { it.classId == "o4" } }
            assertTrue(switched.selections.isEmpty())
            assertFalse(switched.hasChanges)
            restored.startEditing("o4")
            assertTrue(restored.state.first { it.selections.isEmpty() }.selections.isEmpty())
        } finally { owner.clearAndAwait(*created.toTypedArray()); Dispatchers.resetMain() }
    }

    @Test fun failedClassWriteDoesNotClearPreviousCacheOrLoadedMarkers() = runBlocking {
        coordinator.sync(SyncRequest.full())
        val before = t.timetableRepo.getLessonsOnce("o3", LocalDate.now(), LocalDate.now().plusDays(28))
        val loaded = t.notificationsRepo.observeLoadedResources().first()
        val brokenSettings = object : SettingsRepository by settings {
            override suspend fun setSelectedClassId(id: String) { throw IOException("ENOSPC") }
        }
        val broken = TestCoordinator(context, db, brokenSettings, timetable, subs, anns, sink)
        broken.coordinator.resetCacheAndResync("o4")
        eventually({ broken.coordinator.operationError.value }, { it != null })
        assertEquals("o3", settings.selectedClassId.first())
        assertEquals(loaded, t.notificationsRepo.observeLoadedResources().first())
        assertEquals(before, t.timetableRepo.getLessonsOnce("o3", LocalDate.now(), LocalDate.now().plusDays(28)))
        assertFalse(broken.coordinator.isSyncing.first())
    }

    @Test fun infrastructureFailureReturnsOutcomeAndReleasesBusyState() = runBlocking {
        val brokenNotifications = object : NotificationsRepository by t.notificationsRepo {
            override fun observeLoadedResources() = flow<Set<String>> { throw IOException("Błąd odczytu bazy") }
        }
        val broken = SyncCoordinator(settings, t.timetableRepo, t.substitutionsRepo, t.announcementsRepo,
            brokenNotifications, SubstitutionNotifier(settings, t.timetableRepo, sink),
            sink, WidgetUpdater(context),
            LessonReminderScheduler(context, settings, t.timetableRepo), db)
        val outcome = broken.sync(SyncRequest.full())
        assertTrue(outcome.succeeded.isEmpty())
        assertEquals(SyncRequest.ALL_SOURCES, outcome.failures.keys)
        assertFalse(broken.isSyncing.first())
    }

    @Test fun firstFailureAfterUpgradeRetainsPreviouslyStoredSuccessTime() = runBlocking {
        db.syncStateDao().upsert(SyncStateEntity("source_${SyncOutcome.SUBSTITUTIONS}", 1234L, "ok", null))
        subs.error = IOException("offline")
        coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertEquals(Instant.ofEpochSecond(1234L), coordinator.observeSourceLastSuccess(SyncOutcome.SUBSTITUTIONS).first())
    }


    @Test
    fun failedUpdateDismissDoesNotCrashTheApp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val updates = object : UpdateRepository {
            override val availableUpdate = flowOf<AppUpdate?>(null)
            override suspend fun check(force: Boolean) = Result.success<AppUpdate?>(null)
            override suspend fun dismiss(versionName: String) { throw SQLiteFullException("Pełny dysk") }
        }
        val vm = DashboardViewModel(settings, t.substitutionsRepo,
            t.announcementsRepo, t.notificationsRepo, t.timetableRepo, updates, coordinator)
        val owner = ViewModelStore().apply { put("dashboard", vm) }
        try {
            // Wyjątek poza runCatching runTest zgłasza jako nieobsłużony i test pada.
            vm.dismissUpdate("9.9.9")
        } finally {
            owner.clear()
            Dispatchers.resetMain()
        }
    }

    private suspend fun interruptAfterWithdrawal() {
        subs.items = listOf(sub("1D", "A"))
        coordinator.sync(SyncRequest.full())
        subs.items = listOf(sub("1E", "B"))
        // Zapis do Room bez kroku powiadomień. Nowy koordynator ma tylko stan z bazy.
        SubstitutionsRepositoryImpl(subs, db.substitutionDao(), db).syncAll().getOrThrow()
    }

    @Test fun withdrawalSurvivesRestartAndIsSentOnce() = runBlocking<Unit> {
        interruptAfterWithdrawal()
        val restarted = newCoordinator().coordinator
        repeat(2) { restarted.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS)) }
        assertEquals(1, sink.withdrawals.size)
    }

    @Test fun restoredLessonCancelsPendingWithdrawal() = runBlocking<Unit> {
        interruptAfterWithdrawal()
        subs.items = listOf(sub("1D", "A").copy(roomOrInfo = "201"))
        newCoordinator().coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))
        assertTrue(sink.withdrawals.isEmpty())
        assertEquals(1, sink.substitutions.size)
    }
}
