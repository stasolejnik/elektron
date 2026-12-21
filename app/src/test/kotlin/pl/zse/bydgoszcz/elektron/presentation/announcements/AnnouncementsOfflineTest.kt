package pl.zse.bydgoszcz.elektron.presentation.announcements

import java.time.LocalTime
import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.dto.*
import pl.zse.bydgoszcz.elektron.data.remote.sources.*
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.data.repository.networkSnapshots
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.IOException
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.NetworkStatus
import pl.zse.bydgoszcz.elektron.testutil.*
import java.time.Instant

/** Bez internetu: cała zapisana lista ogłoszeń, nie tylko te z pobraną treścią. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementsOfflineTest {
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
    private fun announcement(id: String, saved: Boolean, minutesAgo: Long) = Announcement(
        id = id, title = "Ogłoszenie $id", url = "https://zse.bydgoszcz.pl/$id", publishedAt = Instant.now().minusSeconds(minutesAgo * 60),
        excerpt = "Zapowiedź $id", coverImageUrl = null, fullHtml = if (saved) "<p>Treść</p>" else null,
        isFavorite = false, source = AnnouncementSource.RSS_NEWS)

    @Test fun offlineListKeepsAnnouncementsWithoutDownloadedContent() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val db = inMemoryDb()
        val owner = ViewModelStore()
        var created: AnnouncementsViewModel? = null
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val fixture = TestCoordinator(context, db, FakeSettings(classId = null), Offline, Offline, Offline, Offline)
            val list = listOf(announcement("a", saved = false, minutesAgo = 5), announcement("b", saved = true, minutesAgo = 10))
            var countCalls = 0
            val repo = object : AnnouncementsRepository by fixture.announcementsRepo {
                override fun observeAll(): Flow<List<Announcement>> = flowOf(list)
                override val archiveGeneration = flowOf(0L)
                override suspend fun count(): Int { countCalls++; return list.size }
            }
            val offline = object : NetworkStatus { override val online: Flow<Boolean> = flowOf(false) }
            val vm = AnnouncementsViewModel(repo, fixture.coordinator, offline).also { created = it }
            owner.put("announcements", vm)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            val state = vm.state.first { it.ready }
            assertTrue(state.offline)
            assertEquals(listOf("a", "b"), state.items.map { it.id })
            vm.setQuery("zapowiedz B")
            assertEquals(listOf("b"), vm.state.first { it.query == "zapowiedz B" }.items.map { it.id })
            vm.loadMore()
            runCurrent()
            assertEquals(0, countCalls)
        } finally { owner.clearAndAwait(*listOfNotNull(created).toTypedArray()); db.close(); Dispatchers.resetMain() }
    }

    @Test fun connectionIsReadAfterRegistrationAndRecoversAfterTemporaryError() = runTest {
        var registered = false
        var changed: () -> Unit = {}
        var fail = false
        val states = mutableListOf<Boolean>()
        val online = networkSnapshots(register = { notify ->
            changed = notify
            registered = true
            val stop: () -> Unit = { registered = false }
            stop
        }, current = {
            check(registered)
            if (fail) throw SecurityException()
            false
        })
        val job = launch { online.take(3).toList(states) }
        runCurrent()
        assertTrue(registered)
        assertEquals(listOf(false), states)
        fail = true
        changed()
        runCurrent()
        fail = false
        changed()
        job.join()
        assertEquals(listOf(false, true, false), states)
        assertFalse(registered)
    }

    @Test fun failedRegistrationDoesNotLockTheListOffline() = runTest {
        var attempts = 0
        var stopped = false
        val states = networkSnapshots(register = {
            if (++attempts == 1) throw IllegalStateException()
            val stop: () -> Unit = { stopped = true }
            stop
        }, current = { false }).take(2).toList()
        assertEquals(listOf(true, false), states)
        assertTrue(stopped)
        assertEquals(2, attempts)
    }

    @Test fun deniedRegistrationStillAllowsManualRequests() = runTest {
        var attempts = 0
        val states = networkSnapshots(register = {
            attempts++
            throw SecurityException()
        }, current = { false }).toList()
        assertEquals(listOf(true), states)
        assertEquals(1, attempts)
    }
}
