package pl.zse.bydgoszcz.elektron.presentation.announcements

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.AnnouncementSource
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.NetworkStatus
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.work.NotificationSink

/**
 * Pusta lista ogłoszeń mówi, dlaczego jest pusta i co zrobić. O zapisanych ogłoszeniach - tylko gdy jakieś są.
 * Przy wyszukiwaniu ostatni wynik da się wysunąć nad klawiaturę, a w poziomie od razu widać pierwszy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class AnnouncementsScreenTest {
    /** Strona szkoły nie odpowiada ([down]) albo nie ma na niej żadnego ogłoszenia. */
    private class School(private val down: Boolean) : TimetableSource, SubstitutionsSource, AnnouncementsSource, NotificationSink {
        private fun <T> answer(empty: T): T = if (down) throw IOException() else empty
        override suspend fun fetchSidebar(): List<ClassListItemDto> = throw IOException()
        override suspend fun fetchTimetable(classId: String): TimetableDto = throw IOException()
        override suspend fun fetchSubstitutions(): List<SubstitutionDto> = answer(emptyList())
        override suspend fun fetchNewsFeed(): List<RssItemDto> = answer(emptyList())
        override suspend fun fetchLatestFeed(): List<RssItemDto> = answer(emptyList())
        override suspend fun fetchArticleHtml(url: String): String? = null
        override suspend fun fetchArchivePage(page: Int) = emptyList<ArchiveItemDto>()
        override suspend fun fetchArticleDate(url: String): Instant? = null
        override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) {}
        override suspend fun postAnnouncement(ann: Announcement) {}
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) {}
    }

    private val saved = Announcement(id = "a", title = "Zebranie", url = "https://zse.bydgoszcz.pl/a", publishedAt = Instant.now(),
        excerpt = "Zapowiedź", coverImageUrl = null, fullHtml = null, isFavorite = false, source = AnnouncementSource.RSS_NEWS)

    private fun screen(online: Boolean, down: Boolean, list: List<Announcement>, look: GlassSetting = GlassSetting(enabled = false),
        check: ComposeHost.() -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = inMemoryDb()
        val school = School(down)
        val data = TestCoordinator(app, db, FakeSettings(classId = null), school, school, school, school)
        val repo = object : AnnouncementsRepository by data.announcementsRepo {
            override fun observeAll(): Flow<List<Announcement>> = flowOf(list)
        }
        val model = AnnouncementsViewModel(repo, data.coordinator, object : NetworkStatus { override val online = flowOf(online) })
        val store = ViewModelStore().apply { put("announcements", model) }
        try {
            ComposeHost { ElektronTheme(darkTheme = false, glass = look) { AnnouncementsScreen(model) } }.use { host ->
                model.refresh()
                host.until("koniec odświeżania") { model.state.value.run { ready && !isRefreshing && !isInitialLoading } }
                host.frames()
                host.check()
            }
        } finally {
            val job = model.viewModelScope.coroutineContext[Job]!!
            store.clear()
            val end = System.nanoTime() + 10_000_000_000
            while (!job.isCompleted && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
            db.close()
        }
    }

    @Test fun offlineWithNothingSavedDoesNotPromiseSavedAnnouncements() = screen(online = false, down = true, list = emptyList()) {
        assertNotNull("${texts()}", find("Brak zapisanych ogłoszeń"))
        assertNotNull("${texts()}", find("Brak internetu. Pociągnij w dół, aby spróbować ponownie."))
        assertNull("${texts()}", find("pokazuję ogłoszenia zapisane"))
    }

    @Test fun failedDownloadIsNotShownAsNoAnnouncements() = screen(online = true, down = true, list = emptyList()) {
        assertNotNull("${texts()}", find("Nie udało się pobrać ogłoszeń"))
        assertNull("${texts()}", find("Brak ogłoszeń"))
    }

    @Test fun offlineWithSavedAnnouncementsSaysWhatIsMissing() = screen(online = false, down = true, list = listOf(saved)) {
        assertNotNull("${texts()}", find("Zebranie"))
        assertNotNull("${texts()}", find("Brak internetu - pokazuję ogłoszenia zapisane na telefonie."))
        assertNull("${texts()}", find("Brak zapisanych"))
    }

    @Test fun emptySchoolPageIsSimplyEmpty() = screen(online = true, down = false, list = emptyList()) {
        assertNotNull("${texts()}", find("Brak ogłoszeń"))
        assertNull("${texts()}", find("Pociągnij w dół"))
    }

    @Test fun lastResultCanBeMovedAboveTheKeyboard() = listOf(false, true).forEach { glass ->
        val results = (1..8).map { saved.copy(id = "$it", title = "Zebranie nr $it", url = "https://zse.bydgoszcz.pl/$it", publishedAt = saved.publishedAt.minusSeconds(it * 60L)) }
        screen(online = true, down = false, list = results, look = GlassSetting(enabled = glass)) {
            keyboard(300)
            scrollToEnd()
            val last = node("Zebranie nr 8").boundsInRoot
            assertTrue("szkło=$glass $last", last.bottom <= 640 - 300 && last.top > 0)
            keyboard(0)
            assertTrue("szkło=$glass ${texts()}", node("Zebranie nr 8").boundsInRoot.bottom > 640 - 300)
        }
    }

    @Test @Config(qualifiers = "w760dp-h360dp-land-mdpi") fun firstResultIsSeenAboveTheKeyboardInLandscape() = listOf(false, true).forEach { glass ->
        screen(online = true, down = false, list = listOf(saved), look = GlassSetting(enabled = glass)) {
            keyboard(190)
            val result = node("Zebranie").boundsInRoot
            assertTrue("szkło=$glass $result", result.height >= 40 && result.bottom <= 360 - 190)
            keyboard(0)
            assertNotNull("szkło=$glass ${texts()}", nodes().firstOrNull { label(it) == "Ogłoszenia" })
        }
    }
}
