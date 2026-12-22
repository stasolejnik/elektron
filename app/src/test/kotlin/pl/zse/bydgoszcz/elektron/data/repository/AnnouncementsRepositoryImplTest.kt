package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AnnouncementEntity
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import java.time.Instant
import pl.zse.bydgoszcz.elektron.data.local.SAVED_CONTENT_MARKER
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnnouncementsRepositoryImplTest {

    private class FakeSource : AnnouncementsSource {
        var news: List<RssItemDto> = emptyList()
        var latest: List<RssItemDto> = emptyList()
        var newsError: Exception? = null
        var latestError: Exception? = null
        var archive: Map<Int, List<ArchiveItemDto>> = emptyMap()
        var article: String? = "<p>Treść offline</p>"
        var articleCalls = 0
        var articleGate: CompletableDeferred<Unit>? = null
        var dateGate: CompletableDeferred<Unit>? = null
        val dateStarted = CompletableDeferred<Unit>()
        var dateOf: (String) -> Instant? = { Instant.parse("2025-01-10T10:00:00Z") }
        val requestedPages = mutableListOf<Int>()
        override suspend fun fetchNewsFeed(): List<RssItemDto> { newsError?.let { throw it }; return news }
        override suspend fun fetchLatestFeed(): List<RssItemDto> { latestError?.let { throw it }; return latest }
        override suspend fun fetchArticleHtml(url: String): String? {
            articleCalls++
            articleGate?.await()
            return article
        }
        override suspend fun fetchArchivePage(page: Int): List<ArchiveItemDto> {
            requestedPages += page
            return archive[page].orEmpty()
        }
        override suspend fun fetchArticleDate(url: String): Instant? {
            dateStarted.complete(Unit)
            dateGate?.await()
            return dateOf(url)
        }
    }

    private lateinit var db: AppDatabase
    private val source = FakeSource()
    private lateinit var repo: AnnouncementsRepositoryImpl

    private fun rss(guid: String) = RssItemDto(guid, "Tytuł $guid", guid, "Mon, 28 Sep 2026 10:00:00 +0200", "Opis", RssItemDto.Source.RSS_NEWS)
    private fun archiveItem(url: String) = ArchiveItemDto(url, "Archiwalne $url", "Opis", null)

    @Before fun setUp() {
        db = inMemoryDb()
        repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db)
    }

    @After fun tearDown() = db.close()

    @Test
    fun feedWithOnlyUnreadableItemsIsAFailureNotASilentSuccess() = runTest {
        source.news = listOf(rss("https://zse/a").copy(pubDate = "wczoraj"))
        assertTrue(repo.syncAll().isFailure)
        // Jeden czytelny wpis wystarczy.
        source.news = listOf(rss("https://zse/a").copy(pubDate = "wczoraj"), rss("https://zse/b"))
        assertTrue(repo.syncAll().isSuccess)
        assertEquals(listOf("https://zse/b"), repo.getAll().map { it.id })
    }

    @Test
    fun syncKeepsDownloadedArticleContent() = runTest {
        // REPLACE przy syncu kasował pobraną treść artykułu.
        db.announcementDao().upsertAll(listOf(AnnouncementEntity(
            id = "https://zse/a", title = "A", url = "https://zse/a", publishedAtEpochSeconds = 1_800_000_000,
            excerpt = null, coverImageUrl = null, fullHtml = "<p>treść</p>", isRead = false, source = "RSS_NEWS"
        )))
        source.news = listOf(rss("https://zse/a"))
        repo.syncAll()
        assertEquals("<p>treść</p>", db.announcementDao().getById("https://zse/a")?.fullHtml)
    }

    @Test
    fun oneFailedChannelIsNotAFailureOfAll() = runTest {
        // Kanał RSS z błędem HTTP przy działającym drugim: ogłoszenia z drugiego się zapisują.
        source.newsError = IOException("Ogłoszenia: HTTP 503 dla rss.xml")
        source.latest = listOf(rss("https://zse/z-latest"))
        assertTrue(repo.syncAll().isSuccess)
        assertEquals(1, db.announcementDao().count())
    }

    @Test
    fun bothChannelsFailedIsAFailure() = runTest {
        source.newsError = IOException("Ogłoszenia: HTTP 503 dla rss.xml")
        source.latestError = IOException("Ogłoszenia: HTTP 503 dla rsslatest.xml")
        assertTrue(repo.syncAll().isFailure)
    }

    @Test
    fun cancellationIsNotReportedAsFailedSync() = runTest {
        // runCatching łapał anulowanie: anulowany sync wracał jako "porażka" zamiast się zatrzymać.
        source.newsError = CancellationException("anulowano")
        source.latestError = CancellationException("anulowano")
        try {
            repo.syncAll()
            Assert.fail("Anulowanie musi lecieć dalej")
        } catch (_: CancellationException) {
        }
    }

    @Test
    fun loadOlderSkipsKnownUrlsAndDetectsEnd() = runTest {
        source.news = listOf(rss("https://zse/nowe"))
        repo.syncAll()
        source.archive = mapOf(1 to listOf(archiveItem("https://zse/nowe"), archiveItem("https://zse/stare")))
        val first = repo.loadOlder().getOrThrow()
        assertEquals(1, first.added)                       // "nowe" było już z RSS
        val second = repo.loadOlder().getOrThrow()          // strona 2 pusta = koniec archiwum
        assertTrue(second.exhausted)
        assertEquals(2, db.announcementDao().count())
    }

    @Test fun networkErrorWhileReadingADateDoesNotInventOne() = runTest {
        val dates = (1..3).associate { "https://zse/$it" to Instant.parse("2026-11-${20 - it}T10:00:00Z") }
        var unreachable = setOf("https://zse/2")
        source.dateOf = { url -> if (url in unreachable) throw IOException("timeout") else dates[url] }
        source.archive = mapOf(1 to dates.keys.map(::archiveItem), 2 to listOf(archiveItem("https://zse/4")))
        assertEquals(2, repo.loadOlder().getOrThrow().added)
        assertEquals(listOf("https://zse/1", "https://zse/3"), repo.getAll().map { it.id })
        // "Pokaż więcej" wraca na tę samą stronę i dodaje tylko brakujący wpis z prawdziwą datą.
        unreachable = emptySet()
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        assertEquals(listOf(1, 1), source.requestedPages)
        assertEquals(dates.toList(), repo.getAll().map { it.id to it.publishedAt })
    }

    @Test fun oneBrokenArticleDoesNotBlockTheArchive() = runTest {
        source.dateOf = { url -> if (url == "https://zse/1") throw IOException("HTTP 500") else Instant.parse("2025-01-10T10:00:00Z") }
        source.archive = mapOf(1 to listOf(archiveItem("https://zse/1")), 2 to listOf(archiveItem("https://zse/2")))
        repeat(2) { assertTrue(repo.loadOlder().isFailure) }
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        assertEquals(listOf("https://zse/2"), repo.getAll().map { it.id })
    }

    @Test fun articleWithoutADateKeepsItsPlaceOnTheList() = runTest {
        val dates = mapOf("https://zse/1" to Instant.parse("2026-11-19T10:00:00Z"), "https://zse/3" to Instant.parse("2026-11-12T10:00:00Z"))
        source.news = listOf(rss("https://zse/rss").copy(pubDate = "Fri, 18 Dec 2026 10:00:00 +0100"))
        repo.syncAll().getOrThrow()
        source.dateOf = { dates[it] }
        source.archive = mapOf(1 to (1..3).map { archiveItem("https://zse/$it") })
        assertEquals(3, repo.loadOlder().getOrThrow().added)
        assertEquals(listOf("rss", "1", "2", "3"), repo.getAll().map { it.id.substringAfterLast('/') })
    }

    @Test fun syncDoesNotDeleteOldArticlesWhileTheArchiveIsBrowsed() = runTest {
        source.dateOf = { Instant.now().minusSeconds(900L * 24 * 60 * 60) }
        source.news = listOf(rss("https://zse/nowe"))
        source.archive = mapOf(1 to listOf(archiveItem("https://zse/stare")))
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        repo.syncAll().getOrThrow()
        assertEquals(2, db.announcementDao().count())
        // Po ponownym uruchomieniu synchronizacja sprząta, a archiwum zaczyna się od pierwszej strony i znów je wczyta.
        repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db)
        repo.syncAll().getOrThrow()
        assertEquals(listOf("https://zse/nowe"), repo.getAll().map { it.id })
        assertEquals(1, repo.loadOlder().getOrThrow().added)
    }

    @Test fun overlappingFeedsDoNotRewriteIdenticalAnnouncement() = runTest {
        val item = rss("https://zse/a")
        source.news = listOf(item)
        source.latest = listOf(item.copy(source = RssItemDto.Source.RSS_LATEST))
        assertTrue(repo.syncAll().isSuccess)
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE audit_writes (value INTEGER)")
        sql.execSQL("CREATE TRIGGER audit_ann AFTER INSERT ON announcements BEGIN INSERT INTO audit_writes VALUES (1); END")
        assertTrue(repo.syncAll().isSuccess)
        sql.query("SELECT COUNT(*) FROM audit_writes").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        assertEquals("RSS_LATEST", db.announcementDao().getById(item.guid)?.source)
    }
    @Test fun favoriteSurvivesRssPushAndRetention() = runTest {
        val id = "https://zse/favorite"
        source.news = listOf(rss(id))
        repo.syncAll().getOrThrow()
        repo.toggleFavorite(id)
        repo.loadFullArticle(id).getOrThrow()
        repo.syncAll().getOrThrow()
        repo.upsertOne(repo.observeById(id).first()!!.copy(title = "Zmieniony", isFavorite = false))
        db.announcementDao().deleteOlderThan(Long.MAX_VALUE)
        val saved = repo.observeById(id).first()!!
        assertTrue(saved.isFavorite)
        assertEquals("<p>Treść offline</p>", saved.fullHtml)
        // Lista niesie tylko znacznik zapisanej treści, nie samą treść.
        assertEquals(SAVED_CONTENT_MARKER, repo.observeAll().first().single().fullHtml)
        Assert.assertNull(repo.observeLatest(1).first().single().fullHtml)
        repo.loadFullArticle(id).getOrThrow()
        assertEquals(1, source.articleCalls)
        repo.toggleFavorite(id)
        db.announcementDao().deleteOlderThan(Long.MAX_VALUE)
        Assert.assertNull(db.announcementDao().getById(id))
    }

    @Test fun favoriteChangeDuringDownloadIsPreserved() = runTest {
        val id = "https://zse/a"
        source.news = listOf(rss(id))
        repo.syncAll().getOrThrow()
        source.articleGate = CompletableDeferred()
        val job = async { repo.loadFullArticle(id).getOrThrow() }
        withTimeout(10_000) { while (source.articleCalls == 0) delay(10) }
        repo.toggleFavorite(id)
        source.articleGate!!.complete(Unit)
        job.await()
        assertTrue(repo.observeById(id).first()!!.isFavorite)
    }

    @Test fun clearFavoritesKeepsArticlesAndDoesNotRestoreBookmarksOnSync() = runTest {
        source.news = (1..15).map { rss("https://zse/$it") }
        repo.syncAll().getOrThrow()
        source.news.take(14).forEach { repo.toggleFavorite(it.guid) }
        val firstId = source.news.first().guid
        repo.loadFullArticle(firstId).getOrThrow()
        assertEquals(14, repo.clearFavorites())
        assertEquals(0, repo.clearFavorites())
        assertEquals(15, repo.count())
        assertTrue(repo.observeAll().first().none { it.isFavorite })
        assertEquals("<p>Treść offline</p>", repo.observeById(firstId).first()!!.fullHtml)
        repo.syncAll().getOrThrow()
        repo.upsertOne(repo.observeById(firstId).first()!!.copy(title = "Push", isFavorite = true))
        assertTrue(repo.observeAll().first().none { it.isFavorite })
        assertEquals(1, source.articleCalls)
    }

    @Test fun clearFavoritesDuringDownloadDoesNotRestoreBookmark() = runTest {
        val id = "https://zse/a"
        source.news = listOf(rss(id))
        repo.syncAll().getOrThrow()
        repo.toggleFavorite(id)
        source.articleGate = CompletableDeferred()
        val job = async { repo.loadFullArticle(id).getOrThrow() }
        withTimeout(10_000) { while (source.articleCalls == 0) delay(10) }
        assertEquals(1, repo.clearFavorites())
        source.articleGate!!.complete(Unit)
        job.await()
        val article = repo.observeById(id).first()!!
        Assert.assertFalse(article.isFavorite)
        assertEquals("<p>Treść offline</p>", article.fullHtml)
    }

    @Test fun failedArticleDownloadDoesNotLoseFavorite() = runTest {
        source.news = listOf(rss("https://zse/a"))
        repo.syncAll().getOrThrow()
        repo.toggleFavorite("https://zse/a")
        source.article = null
        assertTrue(repo.loadFullArticle("https://zse/a").isFailure)
        assertTrue(repo.observeById("https://zse/a").first()!!.isFavorite)
    }

    @Test fun archiveDoesNotOverwriteArticleSavedWhileItsDateWasDownloading() = runBlocking {
        val id = "https://zse/concurrent"
        source.archive = mapOf(1 to listOf(archiveItem(id)))
        source.dateGate = CompletableDeferred()
        val loading = async { repo.loadOlder().getOrThrow() }
        withTimeout(10_000) { source.dateStarted.await() }
        source.news = listOf(rss(id))
        repo.syncAll().getOrThrow()
        repo.toggleFavorite(id)
        repo.loadFullArticle(id).getOrThrow()
        val saved = db.announcementDao().getById(id)!!
        source.dateGate!!.complete(Unit)
        assertEquals(0, loading.await().added)
        assertEquals(saved, db.announcementDao().getById(id))
        assertTrue(db.announcementDao().getById(id)!!.isFavorite)
    }

    @Test fun favoritesMigrateAndRestoreIntoAnEmptyDatabaseWithoutNetwork() = runBlocking {
        val file = File.createTempFile("favorites-backup", ".json").apply { delete() }
        val store = FavoriteAnnouncementsStore(file)
        val id = "https://zse/backup"
        val existing = AnnouncementEntity(id, "Zapisane", id, 1_800_000_000, "Opis", null, "<b>Offline</b>", false, "RSS_NEWS", true)
        db.announcementDao().upsertAll(listOf(existing))
        try {
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, store)
            repo.observeAll().first()
            assertEquals(existing, store.read()!!.single())
            assertTrue(file.setLastModified(1_000_000L))
            store.write(listOf(existing))
            assertEquals(1_000_000L, file.lastModified())
            db.announcementDao().clearFavorites()
            db.announcementDao().deleteOlderThan(Long.MAX_VALUE)
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, FavoriteAnnouncementsStore(file))
            assertTrue(repo.observeAll().first().single().isFavorite)
            assertEquals("<b>Offline</b>", repo.observeById(id).first()!!.fullHtml)
            repo.clearFavorites()
            db.announcementDao().deleteOlderThan(Long.MAX_VALUE)
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, FavoriteAnnouncementsStore(file))
            assertTrue(repo.observeAll().first().isEmpty())
        } finally { file.delete() }
    }
    /** Uszkodzony plik ulubionych: odłożony obok, ulubione z bazy zostają, a ogłoszenia dalej się pobierają. */
    @Test fun corruptFavoritesFileDoesNotBlockAnnouncements() = runBlocking {
        val file = File.createTempFile("favorites-corrupt", ".json")
        file.writeText("[{\"id\": \"ucięte")
        val id = "https://zse/fav"
        db.announcementDao().upsertAll(listOf(AnnouncementEntity(id, "Zapisane", id, 1_800_000_000, null, null, null, false, "RSS_NEWS", true)))
        try {
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, FavoriteAnnouncementsStore(file))
            assertTrue(repo.syncAll().isSuccess)
            assertTrue(File(file.path + ".corrupt").exists())
            val warning = org.robolectric.shadows.ShadowLog.getLogsForTag("FavoriteAnnouncements").last()
            Assert.assertNull(warning.throwable)
            Assert.assertFalse(warning.msg.contains("ucięte"))
            assertEquals(listOf(id), FavoriteAnnouncementsStore(file).read()!!.map { it.id })
        } finally { file.delete(); File(file.path + ".corrupt").delete() }
    }

    @Test fun resetArchiveRestartsPaginationEvenAfterExhaustion() = runBlocking {
        source.archive = mapOf(1 to listOf(archiveItem("https://zse/1")), 2 to listOf(archiveItem("https://zse/2")))
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        assertTrue(repo.loadOlder().getOrThrow().exhausted)
        val generation = repo.archiveGeneration.first()
        repo.resetArchive { db.announcementDao().deleteOlderThan(Long.MAX_VALUE) }
        assertTrue(repo.archiveGeneration.first() > generation)
        assertEquals(1, repo.loadOlder().getOrThrow().added)
        assertEquals(1, source.requestedPages.last())
    }

    @Test fun failedFavoriteMigrationLeavesOriginalArticleUntouched() = runBlocking {
        val directory = Files.createTempDirectory("favorite-blocked").toFile()
        val blocked = File(directory, "parent").apply { writeText("Not a directory") }
        val store = FavoriteAnnouncementsStore(File(blocked, "favorites.json"))
        val existing = AnnouncementEntity("https://zse/a", "A", "https://zse/a", 1_800_000_000, null, null, "<p>Offline</p>", false, "RSS_NEWS", true)
        db.announcementDao().upsertAll(listOf(existing))
        try {
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, store)
            assertTrue(repo.observeAll().first().single().isFavorite)
            assertEquals(existing, db.announcementDao().getById(existing.id))
        } finally { directory.deleteRecursively() }
    }

    @Test fun failedBookmarkRemovalKeepsDatabaseAndBackupConsistent() = failedBookmarkWrite(clearAll = false, initiallyFavorite = true)
    @Test fun failedBookmarkAdditionKeepsDatabaseAndBackupConsistent() = failedBookmarkWrite(clearAll = false, initiallyFavorite = false)
    @Test fun failedClearFavoritesKeepsDatabaseAndBackupConsistent() = failedBookmarkWrite(clearAll = true, initiallyFavorite = true)

    private fun failedBookmarkWrite(clearAll: Boolean, initiallyFavorite: Boolean) = runBlocking {
        val directory = Files.createTempDirectory("favorite-write-failure").toFile()
        val parent = File(directory, "store").apply { mkdirs() }
        val savedParent = File(directory, "saved-store")
        val file = File(parent, "favorites.json")
        val store = FavoriteAnnouncementsStore(file)
        val existing = AnnouncementEntity("https://zse/a", "A", "https://zse/a", 1_800_000_000, null, null, "<p>Offline</p>", false, "RSS_NEWS", initiallyFavorite)
        db.announcementDao().upsertAll(listOf(existing))
        try {
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, store)
            repo.observeAll().first() // Finish migration before simulating an unavailable directory.
            val originalBackup = file.readText()
            assertTrue(parent.renameTo(savedParent))
            parent.writeText("Not a directory")
            val failure = runCatching { if (clearAll) repo.clearFavorites() else repo.toggleFavorite(existing.id) }
            assertTrue(failure.exceptionOrNull() is IOException)
            assertEquals(existing, db.announcementDao().getById(existing.id))
            assertEquals(initiallyFavorite, repo.observeById(existing.id).first()!!.isFavorite)
            assertTrue(parent.delete())
            assertTrue(savedParent.renameTo(parent))
            assertEquals(originalBackup, file.readText())
            // Retrying after storage recovers must change both copies exactly once.
            if (clearAll) assertEquals(1, repo.clearFavorites()) else repo.toggleFavorite(existing.id)
            val expected = !initiallyFavorite
            assertEquals(expected, db.announcementDao().getById(existing.id)!!.isFavorite)
            assertEquals(if (expected) listOf(existing.id) else emptyList<String>(), store.read()!!.map { it.id })
            repo = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, FavoriteAnnouncementsStore(file))
            assertEquals(expected, repo.observeById(existing.id).first()!!.isFavorite)
        } finally { directory.deleteRecursively() }
    }

    /** Szkoła poprawiła wpis (np. godzinę): zapisana treść zostaje offline, a po otwarciu pobiera się nowa. */
    @Test fun articleEditedBySchoolIsDownloadedAgainOnNextOpening() = runBlocking {
        val id = "https://zse/edited"
        source.news = listOf(rss(id)); source.article = "<p>Zebranie o 17:00</p>"
        assertTrue(repo.syncAll().isSuccess); assertTrue(repo.loadFullArticle(id).isSuccess)
        source.article = "<p>Zebranie o 18:00</p>"
        // Bez zmiany w kanale szkoły zapisana treść wystarcza.
        assertTrue(repo.syncAll().isSuccess); assertTrue(repo.loadFullArticle(id).isSuccess)
        assertEquals("<p>Zebranie o 17:00</p>", repo.observeById(id).first()!!.fullHtml)
        source.news = listOf(rss(id).copy(description = "Nowa godzina"))
        assertTrue(repo.syncAll().isSuccess)
        assertEquals("<p>Zebranie o 17:00</p>", repo.observeById(id).first()!!.fullHtml)
        assertTrue(repo.loadFullArticle(id).isSuccess)
        assertEquals("<p>Zebranie o 18:00</p>", repo.observeById(id).first()!!.fullHtml)
    }

    @Test fun articleSavedByOlderVersionIsDownloadedAgainButKeptWhenOffline() = runBlocking {
        val id = "https://zse/old"
        // Treść bez znacznika wersji - zapisana przez wcześniejszą wersję aplikacji (np. ucięty podgląd).
        db.announcementDao().upsertAll(listOf(AnnouncementEntity(id, "A", id, 1_800_000_000, null, null, "<p>Podgląd</p>", false, "RSS_NEWS", false)))
        source.article = null
        repo.loadFullArticle(id).getOrThrow()
        assertEquals("<p>Podgląd</p>", repo.observeById(id).first()!!.fullHtml)
        source.article = "<p>Cały artykuł</p>"
        repo.loadFullArticle(id).getOrThrow()
        assertEquals("<p>Cały artykuł</p>", repo.observeById(id).first()!!.fullHtml)
        repo.loadFullArticle(id).getOrThrow()
        assertEquals(2, source.articleCalls)
    }

    @Test fun explicitRefreshReplacesIncompleteCacheAndFailurePreservesFullArticle() = runBlocking {
        source.news = listOf(rss("https://zse/refresh"))
        repo.syncAll().getOrThrow()
        source.article = "<p>Stary fragment.</p>"
        repo.loadFullArticle("https://zse/refresh").getOrThrow()
        source.article = "<p>Pełny pierwszy akapit.</p><p>Pełny drugi akapit.</p>"
        repo.loadFullArticle("https://zse/refresh").getOrThrow()
        assertEquals(1, source.articleCalls)
        repo.refreshFullArticle("https://zse/refresh").getOrThrow()
        assertEquals(2, source.articleCalls)
        assertTrue(repo.observeById("https://zse/refresh").first()!!.fullHtml!!.contains("Pełny drugi"))
        source.article = null
        assertTrue(repo.refreshFullArticle("https://zse/refresh").isFailure)
        assertTrue(repo.observeById("https://zse/refresh").first()!!.fullHtml!!.contains("Pełny drugi"))
    }

    @Test fun scatteredFavoritesNeverCauseArchivePagesToBeSkipped() = runTest {
        db.announcementDao().upsertAll((1..30).map { n -> AnnouncementEntity(
            id = "favorite-$n", title = "Ulubione", url = "https://zse/favorite-$n", publishedAtEpochSeconds = 1_800_000_000,
            excerpt = null, coverImageUrl = null, fullHtml = null, isRead = false, source = "RSS_NEWS", isFavorite = true) })
        source.archive = mapOf(1 to listOf(archiveItem("https://zse/missing-first-page")))
        assertTrue(repo.loadOlder().isSuccess)
        assertEquals(listOf(1), source.requestedPages)
        assertTrue(repo.getAll().any { it.url == "https://zse/missing-first-page" })
    }


    @Test fun restoreCombinesNewerHeaderWithOnlyOfflineCopy() = runBlocking {
        val store = FavoriteAnnouncementsStore(null)
        val article = AnnouncementEntity("id", "Stary", "https://zse/a", 1_800_000_000,
            null, null, "<p>Treść</p>", false, "RSS_NEWS", true)
        store.write(listOf(article))
        db.announcementDao().upsertAll(listOf(article.copy(title = "Nowy", fullHtml = null)))
        val restored = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, store)
        restored.observeAll().first()
        val expected = article.copy(title = "Nowy")
        assertEquals(expected, db.announcementDao().getById("id"))
        assertEquals(listOf(expected), store.read())
    }

    @Test fun archiveCannotReplaceFavoriteWhenRssLinkChangedButGuidStayed() = runBlocking {
        val saved = AnnouncementEntity("https://zse/a", "Tytuł", "https://zse/b", 1_800_000_000,
            null, null, "<p>Treść</p>", false, "RSS_NEWS", true)
        db.announcementDao().upsertAll(listOf(saved))
        source.archive = mapOf(1 to listOf(archiveItem(saved.id)))
        assertEquals(0, repo.loadOlder().getOrThrow().added)
        assertEquals(saved, db.announcementDao().getById(saved.id))
        Assert.assertFalse(source.dateStarted.isCompleted)
    }

    @Test fun restoreMoreThanSqliteParameterLimit() = runBlocking {
        val store = FavoriteAnnouncementsStore(null)
        val articles = (1..1100).map { n -> AnnouncementEntity("id$n", "Tytuł", "https://zse/$n",
            1_800_000_000, null, null, null, false, "RSS_NEWS", true) }
        store.write(articles)
        val restored = AnnouncementsRepositoryImpl(source, db.announcementDao(), db, store)
        assertEquals(1100, restored.observeAll().first().size)
        assertEquals(1100, db.announcementDao().getFavorites().size)
    }

    @Test fun archiveContinuesPastTwelveCachedPagesAfterRestart() = runTest {
        val pages = (1..13).associateWith { page -> (1..5).map { archiveItem("https://zse/$page/$it") } }
        source.archive = pages
        db.announcementDao().upsertAll(pages.values.take(12).flatten().map {
            AnnouncementEntity(it.url, it.title, it.url, 1_800_000_000, null, null, null, false, "RSS_NEWS")
        })
        assertEquals(5, repo.loadOlder().getOrThrow().added)
        assertEquals((1..13).toList(), source.requestedPages)
        assertTrue(repo.loadOlder().getOrThrow().exhausted)
        assertEquals(14, source.requestedPages.last())
    }
}
