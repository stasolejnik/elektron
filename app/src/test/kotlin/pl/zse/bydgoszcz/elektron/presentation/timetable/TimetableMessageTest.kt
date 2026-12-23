package pl.zse.bydgoszcz.elektron.presentation.timetable

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import pl.zse.bydgoszcz.elektron.work.LocalNotificationSink
import pl.zse.bydgoszcz.elektron.work.NoteReminderScheduler
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalTime

/** Nieudane odświeżenie planu: komunikat naprawdę widać, a potem znika i nie wraca. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class TimetableMessageTest {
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

    @Test fun failedRefreshIsShownAndThenDisappears() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = inMemoryDb()
        val files = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val settings = FakeSettings(classId = "o3")
        val data = TestCoordinator(app, db, settings, Offline, Offline, Offline, Offline)
        val notes = LessonNotesRepository(PreferenceDataStoreFactory.create(scope = files,
            produceFile = { File(app.cacheDir, "message-${System.nanoTime()}.preferences_pb") }))
        val plan = TimetableViewModel(settings, data.timetableRepo, data.coordinator)
        val noteModel = LessonNotesViewModel(notes, NoteReminderScheduler(app, notes, settings, data.timetableRepo,
            LocalNotificationSink(app, settings)),
            WidgetUpdater(app), SavedStateHandle(), data.timetableRepo, settings)
        val store = ViewModelStore().apply { put("plan", plan); put("notes", noteModel) }
        try {
            ComposeHost { MaterialTheme { TimetableScreen(viewModel = plan, notesViewModel = noteModel) } }.use { host ->
                host.until("komunikat") { plan.refreshMessage.value != null || host.find(MESSAGE) != null }
                // Dwie sekundy później nadal na ekranie - uczeń ma czas przeczytać.
                host.frames(125)
                assertNotNull("${host.texts()}", host.find(MESSAGE))
                host.frames(500)
                assertNull(host.find(MESSAGE))
                assertNull(plan.refreshMessage.value)
            }
        } finally {
            // Korutyny ViewModeli kończą się na wątku głównym, więc czekanie nie może go zablokować.
            val jobs = listOf(plan, noteModel).map { it.viewModelScope.coroutineContext[Job]!! } + files.coroutineContext[Job]!!
            store.clear(); files.cancel()
            val end = System.nanoTime() + 10_000_000_000
            while (jobs.any { !it.isCompleted } && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
            db.close()
        }
    }

    private companion object { const val MESSAGE = "Nie udało się odświeżyć" }
}
