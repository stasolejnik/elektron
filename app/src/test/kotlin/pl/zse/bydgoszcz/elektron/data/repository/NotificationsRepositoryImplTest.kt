package pl.zse.bydgoszcz.elektron.data.repository

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationsRepositoryImplTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: NotificationsRepositoryImpl

    @Before fun setUp() {
        db = inMemoryDb()
        repo = NotificationsRepositoryImpl(db.notificationDao(), db.syncStateDao())
    }

    @After fun tearDown() = db.close()

    @Test
    fun seenIdsWithCommasRoundTrip() = runTest {
        // Bug: ID ogłoszeń to URL-e z przecinkami; zapis z separatorem "," je rozcinał
        // i każdy sync powiadamiał o tych samych ogłoszeniach od nowa.
        val ids = setOf("https://zse.bydgoszcz.pl/a-w1,10,117294.html", "https://zse.bydgoszcz.pl/b-w1,400,1.html")
        repo.setSeenAnnouncementIds(ids)
        assertEquals(ids, repo.getSeenAnnouncementIds())
    }

    @Test
    fun viewedSubstitutionsDistinguishNeverOpenedFromEmpty() = runTest {
        // null - zakładka Zastępstwa jeszcze nie otwierana (bez znaczników "Nowe"); pusty zbiór - otwierana, bez zastępstw.
        assertNull(repo.getViewedSubstitutions())
        repo.setViewedSubstitutions(emptySet())
        assertEquals(emptySet<String>(), repo.getViewedSubstitutions())
        val keys = setOf("sub:1|3|2B|0|KOWALSKI\u0002id\u00011f", "sub:1|5|2B|1|LIS\u0002id2\u0001a")
        repo.setViewedSubstitutions(keys)
        assertEquals(keys, repo.getViewedSubstitutions())
    }

    @Test
    fun seenNoticesAreRememberedForOneClass() = runTest {
        val day = LocalDate.of(2027, 1, 12)
        assertNull(repo.getSeenNotices("o3"))
        // Pusty tekst: informacja tylko dla innych klas. Brak informacji to też zapisany stan, a nie jego brak.
        val texts = mapOf(day to "lekcje skrócone do 30 min", day.plusDays(1) to "")
        repo.setSeenNotices("o3", texts)
        assertEquals(texts, repo.getSeenNotices("o3"))
        assertNull("inna klasa widzi inne linie", repo.getSeenNotices("o4"))
        repo.setSeenNotices("o3", emptyMap())
        assertEquals(emptyMap<LocalDate, String>(), repo.getSeenNotices("o3"))
    }

    @Test
    fun parallelMarkLoadedKeepsAllResources() = runTest {
        // Bug audytu #5: równoległe markLoaded gubiły flagi (wyścig read-modify-write).
        repo.clearLoaded()
        listOf("timetable", "subs", "anns").map { r -> async { repo.markLoaded(r) } }.awaitAll()
        assertEquals(setOf("timetable", "subs", "anns"), repo.observeLoadedResources().first())
    }

    @Test fun repeatedSyncOnlyWritesChangedMarkersAndStillUpdatesLastSyncTime() = runTest {
        suspend fun markers() {
            repo.setSeenSubstitutionIds(setOf("id"))
            repo.setSeenSubstitutionFingerprints(setOf("fp"))
            repo.setSeenAnnouncementIds(setOf("a", "b"))
            repo.setSeenNotices("o3", mapOf(LocalDate.of(2027, 1, 12) to "apel"))
            repo.setViewedSubstitutions(emptySet())
            repo.setLastSyncError(null)
            repo.markLoaded("subs")
        }
        markers()
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE marker_writes (value INTEGER)")
        sql.execSQL("CREATE TRIGGER count_marker AFTER INSERT ON sync_state BEGIN INSERT INTO marker_writes VALUES (1); END")
        fun writes() = sql.query("SELECT COUNT(*) FROM marker_writes").use {
            it.moveToFirst()
            it.getInt(0)
        }
        markers()
        assertEquals(0, writes())
        repo.setSeenAnnouncementIds(setOf("b"))
        repo.setLastSyncError("Błąd połączenia")
        repo.markLoaded("anns")
        assertEquals(3, writes())
        assertEquals(setOf("b"), repo.getSeenAnnouncementIds())
        assertEquals("Błąd połączenia", repo.observeLastSyncError().first())
        assertEquals(setOf("subs", "anns"), repo.observeLoadedResources().first())
        repo.setLastSyncAt(Instant.ofEpochSecond(1))
        repo.setLastSyncAt(Instant.ofEpochSecond(2))
        assertEquals(Instant.ofEpochSecond(2), repo.getLastSyncAt())
    }
}
