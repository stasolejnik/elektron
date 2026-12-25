package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.positionInWindow
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitPreferencesRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitStopCatalog
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.repository.AppUpdate
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateRepository
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardScreen
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardViewModel
import pl.zse.bydgoszcz.elektron.presentation.substitutions.SubstitutionsScreen
import pl.zse.bydgoszcz.elektron.presentation.substitutions.SubstitutionsViewModel
import pl.zse.bydgoszcz.elektron.presentation.timetable.DayPage
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Wiadomość dodana na początku oglądanej listy (nieudane odświeżenie, nowa wersja) jest od razu na ekranie.
 * Zwykła lista trzyma się dotychczasowego pierwszego elementu i nowy trafiał nad widoczną część.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class TopMessageTest {
    private object Offline : TimetableSource, SubstitutionsSource, AnnouncementsSource, NotificationSink {
        override suspend fun fetchSidebar(): List<ClassListItemDto> = throw IOException()
        override suspend fun fetchTimetable(classId: String): TimetableDto = throw IOException()
        override suspend fun fetchSubstitutions(): List<SubstitutionDto> = throw IOException()
        override suspend fun fetchNewsFeed(): List<RssItemDto> = throw IOException()
        override suspend fun fetchLatestFeed(): List<RssItemDto> = throw IOException()
        override suspend fun fetchArticleHtml(url: String): String? = null
        override suspend fun fetchArchivePage(page: Int) = emptyList<ArchiveItemDto>()
        override suspend fun fetchArticleDate(url: String): Instant? = null
        override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) {}
        override suspend fun postAnnouncement(ann: Announcement) {}
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) {}
    }

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = inMemoryDb()
    private val day = LocalDate.of(2026, 10, 22)
    private val settings = FakeSettings("o3").apply { classNameFlow.value = "1D" }
    private val data = TestCoordinator(app, db, settings, Offline, Offline, Offline, Offline)
    private val files = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = ViewModelStore()
    private val models = mutableListOf<ViewModel>()
    private fun <T : ViewModel> T.kept(): T = also { store.put("${models.size}", it); models += it }

    private val updates = object : UpdateRepository {
        override val availableUpdate = flowOf<AppUpdate?>(null)
        override suspend fun check(force: Boolean) = Result.success<AppUpdate?>(null)
        override suspend fun dismiss(versionName: String) = Unit
    }

    /** Sześć lekcji i osiem zastępstw: obie listy są dłuższe niż ekran. */
    private fun fill() = runBlocking {
        AppClock.simulate(day.atTime(6, 30))
        for (number in 1..6) {
            val id = "o3|${day.toEpochDay()}|$number"
            db.lessonDao().upsertAll(listOf(LessonEntity(id, "o3", "1D", day.toEpochDay(), day.dayOfWeek.value, number,
                "%02d:00".format(7 + number), "%02d:45".format(7 + number), null)))
            db.lessonGroupDao().upsertAll(listOf(LessonGroupEntity(id, 0, "historia", "Ko", null, null, "105", null, null, null)))
        }
        db.substitutionDao().upsertAll((1..8).map { SubstitutionEntity("$it", day.plusDays(it / 4L).toEpochDay(), it % 4 + 1, "1D", null,
            "Anna Nowak", "$it", null, "Jan Kowalski") })
    }

    @After fun tearDown() {
        AppClock.reset()
        val jobs = models.map { it.viewModelScope.coroutineContext[Job]!! } + files.coroutineContext[Job]!!
        store.clear(); files.cancel()
        val end = System.nanoTime() + 10_000_000_000
        while (jobs.any { !it.isCompleted } && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        db.close()
    }

    private fun start(check: ComposeHost.(DashboardViewModel) -> Unit) {
        fill()
        val client = OkHttpClient.Builder().addInterceptor { throw IOException() }.build()
        val catalog = TransitStopCatalog(app, client)
        val transit = TransitViewModel(TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = files,
            produceFile = { File(app.cacheDir, "top-${System.nanoTime()}.preferences_pb") })), catalog, TransitJourneyRepository(client, catalog)).kept()
        val model = DashboardViewModel(settings, data.substitutionsRepo, data.announcementsRepo, data.notificationsRepo,
            data.timetableRepo, updates, data.coordinator).kept()
        ComposeHost { MaterialTheme { DashboardScreen(transitViewModel = transit, viewModel = model) } }.use {
            it.until("Start") { model.state.value.ready && it.find("Następna lekcja") != null && it.find("Zastępstwa (") != null }
            it.frames()
            it.check(model)
        }
    }

    private fun substitutions(check: ComposeHost.(SubstitutionsViewModel) -> Unit) {
        fill()
        val model = SubstitutionsViewModel(data.substitutionsRepo, settings, data.timetableRepo, data.coordinator, data.notificationsRepo).kept()
        ComposeHost { MaterialTheme { SubstitutionsScreen(viewModel = model) } }.use {
            it.until("Zastępstwa") { it.find("Anna Nowak") != null }
            it.frames()
            it.check(model)
        }
    }

    /** Góra elementów z napisem [part]. Tylko ułożonych na ekranie - lista ma też przygotowane na zapas. */
    private fun ComposeHost.tops(part: String): List<Float> = nodes().filter { part in label(it) && it.layoutInfo.isPlaced }
        .map { it.layoutInfo.coordinates.positionInWindow().y }

    /** Napis [part] jest na ekranie w całości pod tytułem [title]. */
    private fun ComposeHost.assertShown(part: String, title: String? = null) {
        val start = title?.let { node(it).boundsInWindow.bottom } ?: 0f
        assertTrue("$part: ${tops(part)}, lista od $start\n${texts()}", tops(part).firstOrNull()?.let { it >= start } == true)
    }

    /** Synchronizacja w tle, bez udziału ekranu. */
    private fun ComposeHost.failedSync() {
        var done = false
        files.launch { data.coordinator.sync(SyncRequest.full()); done = true }
        until("koniec synchronizacji") { done }
        frames()
    }

    @Test fun failedPullToRefreshShowsTheErrorOnTheStartScreen() = start { model ->
        assertNull(find(FAILED))
        drag(Offset(180f, 200f), Offset(180f, 560f))
        until("koniec odświeżania") { model.state.value.lastSyncError != null && !model.state.value.isRefreshing }
        frames()
        assertShown(FAILED, "Strona główna")
        assertShown("Spróbuj ponownie", "Strona główna")
    }

    @Test fun failedSyncIsShownAboveTheSubstitutions() = substitutions {
        failedSync()
        assertShown(FAILED, "Zastępstwa")
    }

    /** Informacja szkoły o skróconych lekcjach pobrana w trakcie oglądania planu. */
    @Test fun shortenedDayIsAnnouncedAboveTheLessons() {
        fun lessons(short: Boolean) = (1..9).map { number ->
            val from = LocalTime.of(7 + number, 0)
            Lesson("$number", "o3", "1D", day, DayOfWeek.CZWARTEK, number, from, from.plusMinutes(if (short) 30 else 45),
                listOf(LessonGroup("historia", "Ko", null, null, "105", null, null, null)), null, null,
                shortened = if (short) Lesson.Shortened(from, from.plusMinutes(45), timesChanged = true, uncertain = false, suspended = false) else null)
        }
        var week by mutableStateOf(listOf(TimetableViewModel.DayColumn(day, day.dayOfWeek, lessons(short = false))))
        ComposeHost { MaterialTheme {
            DayPage(day, false, week, day.atTime(6, 30), loading = false, pastWeek = false, Modifier.fillMaxSize(), emptyMap(), {}, {})
        } }.use { host ->
            assertNull(host.find("Skrócone lekcje"))
            week = listOf(TimetableViewModel.DayColumn(day, day.dayOfWeek, lessons(short = true)))
            host.frames()
            host.assertShown("Skrócone lekcje")
        }
    }

    /** Po pociągnięciu listy błąd jest nad nią, więc nie powtarza się na dole ekranu. */
    @Test fun failedPullToRefreshShowsTheErrorOnceInSubstitutions() = substitutions { model ->
        drag(Offset(180f, 200f), Offset(180f, 560f))
        until("koniec odświeżania") { model.lastError.value != null && !model.isRefreshing.value }
        frames(125)
        assertShown(FAILED, "Zastępstwa")
        assertEquals(1, tops(FAILED).size)
    }

    /** Czytnik ekranu odczytuje komunikat z dołu ekranu, więc przy nim zostają oba. */
    @Test fun screenReaderAlsoGetsTheMessageBelow() = substitutions { model ->
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        model.refresh()
        until("komunikat") { tops(FAILED).size == 2 }
        assertShown(FAILED, "Zastępstwa")
    }

    /** Uczeń przewinął listę, zanim odświeżanie się nie udało: błąd widać na dole ekranu. */
    @Test fun failedRefreshIsShownBelowAScrolledList() = substitutions { model ->
        scrollText("Anna Nowak", 260f)
        model.refresh()
        until("komunikat") { tops(FAILED).isNotEmpty() }
        assertTrue("${tops(FAILED)}", tops(FAILED).all { it > 400f })
    }

    /** Czytana, przewinięta lista nie skacze do góry. */
    @Test fun scrolledListStaysInPlace() = substitutions {
        scrollText("Anna Nowak", 260f)
        val before = tops("Anna Nowak")
        failedSync()
        assertEquals(before, tops("Anna Nowak"))
        assertEquals(emptyList<Float>(), tops(FAILED))
    }

    private companion object { const val FAILED = "Nie udało się odświeżyć" }
}
