package pl.zse.bydgoszcz.elektron.domain.sync

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonCellDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonGroupDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsPage
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.repository.AppUpdate
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardViewModel
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.testutil.clearAndAwait
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Powiadomienia o informacjach szkoły i zastępstwa, gdy nie udało się pobrać listy klas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncWithoutClassListTest {
    /** Serwer planu; [error] - nie odpowiada (lista klas i plan). */
    private class Plans : TimetableSource {
        @Volatile var error: Exception? = null
        override suspend fun fetchSidebar(): List<ClassListItemDto> {
            error?.let { throw it }
            return listOf(
                ClassListItemDto("o3", ClassListItemDto.Kind.CLASS, "1A 1A Przykład", "1A", "https://plan.zse.bydgoszcz.pl/plany/o3.html"),
                ClassListItemDto("o4", ClassListItemDto.Kind.CLASS, "1B 1B Przykład", "1B", "https://plan.zse.bydgoszcz.pl/plany/o4.html"),
                ClassListItemDto("n99", ClassListItemDto.Kind.TEACHER, "J.Kowalski (Ko)", "Ko", "https://plan.zse.bydgoszcz.pl/plany/n99.html"),
                ClassListItemDto("s1", ClassListItemDto.Kind.ROOM, "105 Pracownia", "105", "https://plan.zse.bydgoszcz.pl/plany/s1.html"))
        }
        override suspend fun fetchTimetable(classId: String): TimetableDto {
            error?.let { throw it }
            return TimetableDto(classId, "1A 1A Przykład", null, null, (1..5).map { day ->
                LessonCellDto(2, "08:55", "09:40", day, listOf(LessonGroupDto("mat", "Ko", null, "105", null, null, null)), null) })
        }
    }

    /** Strona zastępstw (inny serwer niż plan). */
    private class Page : SubstitutionsSource {
        @Volatile var items: List<SubstitutionDto> = emptyList()
        @Volatile var dates: Set<String> = emptySet()
        @Volatile var notices: Map<String, SchoolNotice> = emptyMap()
        override suspend fun fetchSubstitutions() = items
        override suspend fun fetchPage() = SubstitutionsPage(items.map { it.dateRaw }.toSet() + dates + notices.keys, items, emptySet(), notices = notices)
    }

    private object NoNews : AnnouncementsSource {
        override suspend fun fetchNewsFeed() = emptyList<RssItemDto>()
        override suspend fun fetchLatestFeed() = emptyList<RssItemDto>()
        override suspend fun fetchArticleHtml(url: String): String? = null
        override suspend fun fetchArchivePage(page: Int) = emptyList<ArchiveItemDto>()
        override suspend fun fetchArticleDate(url: String): Instant? = null
    }

    private class Sink : NotificationSink {
        val substitutions = mutableListOf<Substitution>()
        val notices = mutableListOf<String>()
        override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) { substitutions += sub }
        override suspend fun postSchoolNotice(date: LocalDate, notice: SchoolNotice) { notices += notice.text }
        override suspend fun postAnnouncement(ann: Announcement) = Unit
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) = Unit
    }

    private val settings = FakeSettings(classId = "o3").apply { notifyNoticesFlow.value = true }
    private val plans = Plans()
    private val page = Page()
    private val sink = Sink()
    private lateinit var db: AppDatabase
    private lateinit var t: TestCoordinator
    private val day = AppClock.today().with(DayOfWeek.MONDAY).plusWeeks(1).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    private fun substitution() = SubstitutionDto(day, "Jan Kowalski", 2, "1A", null, "316", "A.Testowa", null)

    @Before fun setUp() {
        db = inMemoryDb()
        t = TestCoordinator(ApplicationProvider.getApplicationContext<Context>(), db, settings, plans, page, NoNews, sink)
    }
    @After fun tearDown() = db.close()

    private suspend fun checkSubstitutions() = t.coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS))

    /**
     * Informacja z 07.12.2026 (klasy zmienione): "UWAGA:" w osobnej linii, pod nią sprawa innej klasy. Oczekiwane: uczeń 1A nie dostaje
     * powiadomienia, bo nic go nie dotyczy. Dawniej: powiadomienie o treści "UWAGA:".
     */
    @Test fun headingLeftAfterRemovingOtherClassesIsNotANotification() = runBlocking<Unit> {
        t.coordinator.sync(SyncRequest.full())
        page.notices = mapOf(day to SchoolNotice("UWAGA:\nKlasa 1B (osoby, które nie są na wycieczce) odbywa lekcje wg planu innej klasy."))
        checkSubstitutions()
        assertEquals(emptyList<String>(), sink.notices)
    }

    /** Przebieg z 18.11.2026: informacja znika ze strony na 5 minut i wraca bez zmian. Oczekiwane: jedno powiadomienie. */
    @Test fun noticeRemovedForAMomentIsNotNotifiedTwice() = runBlocking<Unit> {
        page.dates = setOf(day)
        t.coordinator.sync(SyncRequest.full())
        val notice = SchoolNotice("Próbna matura z matematyki.")
        for (notices in listOf(mapOf(day to notice), emptyMap(), mapOf(day to notice))) {
            page.notices = notices
            checkSubstitutions()
        }
        assertEquals(listOf(notice.text), sink.notices)
    }

    /** Kontrola: zwykła nowa informacja i nowe zastępstwo przychodzą dokładnie raz mimo kolejnych sprawdzeń. */
    @Test fun ordinaryNewNoticeAndSubstitutionAreNotifiedOnce() = runBlocking<Unit> {
        page.dates = setOf(day)
        t.coordinator.sync(SyncRequest.full())
        page.items = listOf(substitution())
        page.notices = mapOf(day to SchoolNotice("Próbna matura z matematyki."))
        repeat(3) { checkSubstitutions() }
        assertEquals(1, sink.substitutions.size)
        assertEquals(listOf("Próbna matura z matematyki."), sink.notices)
    }

    /** Serwer planu przestaje odpowiadać (strona zastępstw działa), a uczeń używa "Wyczyść dane podręczne", jak radzi INSTRUKCJA. */
    private suspend fun clearDataWhileThePlanServerIsDown() {
        plans.error = IOException("serwer planu nie odpowiada")
        t.coordinator.resetCacheAndResync("o3")
        withTimeout(10_000) { t.notificationsRepo.observeLastSyncError().first { it != null }; t.coordinator.isSyncing.first { !it } }
        assertTrue("lista klas usunięta i niepobrana", t.timetableRepo.observeClasses().first().isEmpty())
    }

    /**
     * Po czyszczeniu danych nie ma listy klas. Szkoła dodaje zastępstwo dla 1A, potem serwer planu wraca.
     * Oczekiwane: jedno powiadomienie. Dawniej: żadnego, bo wpis zapisano jako widziany.
     */
    @Test fun substitutionFoundWithoutTheClassListIsNotifiedLater() = runBlocking<Unit> {
        page.dates = setOf(day)
        t.coordinator.sync(SyncRequest.full())
        clearDataWhileThePlanServerIsDown()
        page.items = listOf(substitution())
        checkSubstitutions()
        plans.error = null
        t.coordinator.sync(SyncRequest.full())
        assertEquals(1, sink.substitutions.size)
    }

    /**
     * Uczeń czyści dane drugi raz, a serwer planu nadal nie odpowiada. Oczekiwane: zapamiętana nazwa klasy zostaje (aplikacja poznaje po niej,
     * że pod tym samym identyfikatorem jest już inna klasa). Dawniej: nazwa skasowana, bo nie ma jej z czego odczytać.
     */
    @Test fun secondResetKeepsTheRememberedClassName() = runBlocking<Unit> {
        t.coordinator.sync(SyncRequest.full())
        assertEquals("1A", settings.selectedClassName.first())
        plans.error = IOException("serwer planu nie odpowiada")
        repeat(2) {
            t.coordinator.resetCacheAndResync("o3")
            t.coordinator.sync(SyncRequest.full())   // Czeka na koniec czyszczenia.
        }
        assertTrue("dane wyczyszczone", t.timetableRepo.observeClasses().first().isEmpty())
        assertEquals("1A", settings.selectedClassName.first())
    }

    /**
     * Bez listy klas informacja jest zapisywana jako znana w całości, a po powrocie listy tylko z liniami klasy 1A.
     * Oczekiwane: znana informacja nie przychodzi jako nowa. Dawniej: powiadomienie po powrocie serwera planu.
     */
    @Test fun noticeKnownWithoutTheClassListIsNotNotifiedAgain() = runBlocking<Unit> {
        page.notices = mapOf(day to SchoolNotice("Próbna matura z matematyki.\nKlasa 1B na wycieczce."))
        t.coordinator.sync(SyncRequest.full())
        assertEquals("pierwsza synchronizacja tylko zapisuje stan", emptyList<String>(), sink.notices)
        clearDataWhileThePlanServerIsDown()
        plans.error = null
        t.coordinator.sync(SyncRequest.full())
        assertEquals(emptyList<String>(), sink.notices)
    }

    /** Ta sama sytuacja na Starcie: zastępstwo dla 1A jest pobrane, ale nie da się go przypisać. Oczekiwane: "Brak potwierdzonych danych". */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun missingClassListIsNotShownAsNoSubstitutions() = runBlocking<Unit> {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val updates = object : UpdateRepository {
            override val availableUpdate = flowOf<AppUpdate?>(null)
            override suspend fun check(force: Boolean) = Result.success<AppUpdate?>(null)
            override suspend fun dismiss(versionName: String) = Unit
        }
        val vm = DashboardViewModel(settings, t.substitutionsRepo, t.announcementsRepo, t.notificationsRepo, t.timetableRepo, updates, t.coordinator)
        val owner = ViewModelStore().apply { put("start", vm) }
        try {
            page.items = listOf(substitution())
            t.coordinator.sync(SyncRequest.full())
            withTimeout(10_000) { vm.state.first { it.upcomingSubstitutions.size == 1 } }
            clearDataWhileThePlanServerIsDown()
            val state = withTimeout(10_000) { vm.state.first { it.ready && !it.isSyncing && !it.loadingSubs && it.lastSyncError != null } }
            assertTrue("zastępstwo jest w bazie", t.substitutionsRepo.getAllFrom(AppClock.today()).isNotEmpty())
            // DashboardScreen: pusta lista i substitutionsChecked = true to karta "Brak zastępstw".
            assertFalse("Start pisze \"Brak zastępstw\"", state.upcomingSubstitutions.isEmpty() && state.substitutionsChecked)
        } finally { owner.clearAndAwait(vm); Dispatchers.resetMain() }
    }
}
