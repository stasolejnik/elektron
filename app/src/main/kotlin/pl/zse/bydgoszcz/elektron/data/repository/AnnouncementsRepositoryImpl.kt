package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.data.local.existingArchiveKeys
import pl.zse.bydgoszcz.elektron.data.local.getByIds
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.data.local.AnnouncementDao
import pl.zse.bydgoszcz.elektron.data.local.AnnouncementEntity
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.mapper.AnnouncementMapper
import pl.zse.bydgoszcz.elektron.data.mapper.ArticleContent
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.AnnouncementSource
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.domain.model.ArticleContentException
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

@Singleton
class AnnouncementsRepositoryImpl @Inject constructor(
    private val source: AnnouncementsSource,
    private val dao: AnnouncementDao,
    private val db: AppDatabase,
    private val favoritesStore: FavoriteAnnouncementsStore,
    /** Zbiór "widzianych" ogłoszeń - wpisy z archiwum trafiają do niego od razu (null w części testów). */
    private val notifications: NotificationsRepository? = null
) : AnnouncementsRepository {
    internal constructor(source: AnnouncementsSource, dao: AnnouncementDao, db: AppDatabase) :
        this(source, dao, db, FavoriteAnnouncementsStore(null))
    private val favoritesMutex = Mutex()
    private var favoritesReady = false
    private suspend fun restoreFavorites() = favoritesMutex.withLock {
        if (!favoritesReady) {
            val saved = favoritesStore.read().orEmpty().associateBy { it.id }
            val existing = dao.getFavorites().associateBy { it.id }
            val known = existing + dao.getByIds((saved.keys - existing.keys).toList()).associateBy { it.id }
            // Room może mieć nowszy nagłówek, a kopia w pliku jedyną pełną treść.
            // Najpierw scal obie wersje, dopiero potem aktualizuj plik i bazę.
            val merged = (saved.keys + existing.keys).map { id ->
                val row = known[id] ?: saved.getValue(id)
                row.copy(isFavorite = true, fullHtml = row.fullHtml?.takeIf { it.isNotBlank() } ?: saved[id]?.fullHtml)
            }
            favoritesStore.write(merged)
            val changed = merged.filter { it != known[it.id] }
            if (changed.isNotEmpty()) db.withTransaction { dao.upsertAll(changed) }
            favoritesReady = true
        }
    }
    private suspend fun restoreFavoritesForRead() {
        // A full disk must not crash readers or hide articles still present in Room.
        runCatchingCancellable { restoreFavorites() }
            .onFailure { Log.w(TAG, "Nie udało się odtworzyć trwałego zapisu ulubionych; zachowuję bazę", it) }
    }
    private suspend fun persistFavorites() = favoritesMutex.withLock {
        withContext(NonCancellable) { favoritesStore.write(dao.getFavorites()) }
    }


    override suspend fun syncAll(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            restoreFavorites()
            val (newsResult, latestResult) = coroutineScope {
                val news = async { runCatchingCancellable { source.fetchNewsFeed() } }
                val latest = async { runCatchingCancellable { source.fetchLatestFeed() } }
                news.await() to latest.await()
            }
            // Oba kanały z błędem (np. brak internetu) - to porażka synchronizacji, nie "pusto".
            // Dawniej sync kończył się sukcesem bez danych i aplikacja uznawała ogłoszenia za
            // aktualne. Zapisane ogłoszenia zostają nietknięte.
            if (newsResult.isFailure && latestResult.isFailure) {
                throw newsResult.exceptionOrNull() ?: IOException("Ogłoszenia: brak połączenia")
            }
            val news = newsResult.getOrElse { Log.w(TAG, "RSS_NEWS padł", it); emptyList() }
            val latest = latestResult.getOrElse { Log.w(TAG, "RSS_LATEST padł", it); emptyList() }
            val all = news + latest
            if (all.isEmpty()) {
                Log.w(TAG, "Oba kanały puste — nie nadpisuję")
                return@runCatchingCancellable
            }
            val freshEntities = all.mapNotNull(AnnouncementMapper::toEntity).associateBy { it.id }.values.toList()
            // Kanał z wpisami, z których żadnego nie da się odczytać (np. zmieniony format daty),
            // to błąd - dawniej "sukces" bez nowych ogłoszeń.
            if (freshEntities.isEmpty()) throw IllegalStateException("Ogłoszenia: żaden wpis RSS nie dał się odczytać")
            // REPLACE nadpisywał pobraną treść artykułu (fullHtml) przy każdym syncu —
            // scalamy z tym, co już jest w Room, zanim wstawimy.
            db.withTransaction {
                val existingById = dao.getByIds(freshEntities.map { it.id }).associateBy { it.id }
                val entities = freshEntities.map { fresh ->
                    val existing = existingById[fresh.id]
                    if (existing == null) return@map fresh
                    // Zmieniony tytuł albo zapowiedź = szkoła poprawiła wpis. Dawniej raz otwarte ogłoszenie zostawało na zawsze w starej wersji.
                    val edited = existing.title != fresh.title || existing.excerpt != fresh.excerpt
                    val saved = existing.fullHtml?.let { if (edited && ArticleContent.isCurrent(it)) ArticleContent.outdated(it) else it }
                    fresh.copy(fullHtml = saved ?: fresh.fullHtml, isFavorite = existing.isFavorite)
                }
                dao.upsertAll(entities.filter { existingById[it.id] != it })
                dao.deleteDevEntries()
            }
            // Wpisy starsze niż 2 lata, ale nie po "Pokaż więcej" w tym uruchomieniu aplikacji. Archiwum jest wtedy na
            // dalszej stronie, więc usunięte ogłoszenia nie wróciłyby na listę.
            if (archiveMutex.tryLock()) try {
                if (nextArchivePage == null) dao.deleteOlderThan(Instant.now().minusSeconds(60L * 60 * 24 * 730).epochSecond)
            } finally { archiveMutex.unlock() }
            persistFavorites()
        }
    }

    override suspend fun deleteSimulated(): Int = withContext(Dispatchers.IO) { dao.deleteDevEntries() }

    override fun observeAll(): Flow<List<Announcement>> =
        dao.observeAll().onStart { restoreFavoritesForRead() }.map { list -> list.map(AnnouncementMapper::toDomain) }.flowOn(Dispatchers.Default)

    override fun observeLatest(limit: Int): Flow<List<Announcement>> =
        dao.observeLatest(limit).onStart { restoreFavoritesForRead() }.map { list -> list.map(AnnouncementMapper::toDomain) }.flowOn(Dispatchers.Default)

    override suspend fun count(): Int = withContext(Dispatchers.IO) { dao.count() }


    override fun observeById(id: String): Flow<Announcement?> =
        dao.observeById(id).onStart { restoreFavoritesForRead() }.map { it?.let(AnnouncementMapper::toDomain) }.flowOn(Dispatchers.Default)

    override suspend fun toggleFavorite(id: String) = withContext(Dispatchers.IO) {
        restoreFavorites()
        favoritesMutex.withLock {
            withContext(NonCancellable) {
                db.withTransaction {
                    dao.toggleFavorite(id)
                    // A failed durable write must roll back the visible bookmark change.
                    favoritesStore.write(dao.getFavorites())
                }
            }
        }
    }

    override suspend fun clearFavorites(): Int = withContext(Dispatchers.IO) {
        restoreFavorites()
        favoritesMutex.withLock {
            withContext(NonCancellable) {
                db.withTransaction {
                    val count = dao.clearFavorites()
                    favoritesStore.write(emptyList())
                    count
                }
            }
        }
    }

    // Równoległe pobieranie różnych artykułów, jeden zapis tego samego artykułu naraz.
    private val articleLocks = Array(32) { Mutex() }

    override suspend fun loadFullArticle(id: String): Result<Unit> = loadArticle(id, force = false)
    override suspend fun refreshFullArticle(id: String): Result<Unit> = loadArticle(id, force = true)
    private suspend fun loadArticle(id: String, force: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            restoreFavorites()
            articleLocks[Math.floorMod(id.hashCode(), articleLocks.size)].withLock {
                val current = dao.getById(id) ?: throw IOException("Brak zapisanego ogłoszenia")
                val saved = !current.fullHtml.isNullOrBlank()
                // Treść zapisana starszą wersją aplikacji (np. ucięta) - pobieramy od nowa, ale bez
                // internetu zostaje zapisana wersja i nie ma komunikatu o błędzie.
                val outdated = saved && !ArticleContent.isCurrent(current.fullHtml)
                if (!force && saved && !outdated) return@withLock
                val html = try {
                    source.fetchArticleHtml(current.url)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (outdated && !force) return@withLock else throw e
                }
                if (html.isNullOrBlank()) {
                    if (outdated && !force) return@withLock
                    throw ArticleContentException()
                }
                dao.updateArticle(id, ArticleContent.mark(html))
                if (dao.getById(id)?.isFavorite == true) persistFavorites()
            }
        }
    }

    override suspend fun getAll(): List<Announcement> = withContext(Dispatchers.IO) {
        dao.observeAll().first().map(AnnouncementMapper::toDomain)
    }

    // Push FCM może przyjść o ogłoszeniu, które już jest w bazie — scalamy z istniejącym
    // wpisem (np. pobraną treścią artykułu), tak jak w syncAll().
    override suspend fun upsertOne(ann: Announcement) = withContext(Dispatchers.IO) {
        restoreFavorites()
        db.withTransaction {
            val existing = dao.getById(ann.id)
            dao.upsertAll(listOf(AnnouncementEntity(
                id = ann.id,
                title = ann.title,
                url = ann.url,
                publishedAtEpochSeconds = ann.publishedAt.epochSecond,
                excerpt = ann.excerpt,
                coverImageUrl = ann.coverImageUrl,
                fullHtml = existing?.fullHtml ?: ann.fullHtml,
                isRead = false, // kolumna nieużywana (stan "przeczytane" usunięty w 0.3.1)
                source = ann.source.name,
                isFavorite = existing?.isFavorite ?: ann.isFavorite
            )))
        }
        persistFavorites()
    }

    // Następna strona archiwum do pobrania (w pamięci procesu; po restarcie zaczynamy od pierwszej).
    private var nextArchivePage: Int? = null
    /** Ile razy z rzędu ta sama strona archiwum nie wczytała się w całości (błąd przy dacie któregoś wpisu). */
    private var incompleteAttempts = 0
    private val archiveMutex = Mutex()
    override val archiveGeneration = MutableStateFlow(0L)
    override suspend fun resetArchive(clear: suspend () -> Unit) = archiveMutex.withLock {
        clear()
        nextArchivePage = null
        incompleteAttempts = 0
        archiveGeneration.value++
        Unit
    }

    override suspend fun loadOlder(): Result<AnnouncementsRepository.OlderResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            archiveMutex.withLock {
                // Liczba wpisów w bazie nie oznacza liczby kompletnych stron (np. po resecie
                // zostają rozproszone ulubione). Przechodzimy od początku, pomijając znane URL-e.
                var page = nextArchivePage ?: 1
                var added = 0
                var pagesChecked = 0
                // Liczba lokalnych wpisów wyznacza wyłącznie budżet zapytań. Nie pomijamy
                // stron, gdy w bazie zostały tylko pojedyncze ulubione ogłoszenia.
                val budget = (dao.count() / ARCHIVE_PAGE_SIZE + 1).coerceIn(6, MAX_PAGES_PER_CALL)
                while (added == 0 && pagesChecked < budget) {
                    val items = source.fetchArchivePage(page)
                    pagesChecked++
                    if (items.isEmpty()) {
                        // Pierwsza strona zawsze ma wpisy: pusta to przerwa techniczna (kod 200) albo nowy układ, a nie koniec archiwum.
                        if (page == 1) throw SchoolPageChangedException("ogłoszenia")
                        nextArchivePage = page
                        return@withLock AnnouncementsRepository.OlderResult(0, exhausted = true)
                    }
                    val known = dao.existingArchiveKeys(items.map { it.url })
                    val fresh = items.filter { it.url !in known }.distinctBy { it.url }
                    if (fresh.isNotEmpty()) {
                        // Daty tylko dla nowych wpisów, równolegle (najwyżej 5 zapytań).
                        val dates = fresh.chunked(5).flatMap { batch ->
                            coroutineScope {
                                batch.map { item -> async { runCatchingCancellable { source.fetchArticleDate(item.url) } } }
                                    .awaitAll()
                            }
                        }
                        // Błąd sieci przy dacie: wpis czeka na następne "Pokaż więcej". Dawniej zostawał na stałe ze zmyśloną datą.
                        val failure = dates.firstNotNullOfOrNull { it.exceptionOrNull() }
                        var previous: Instant? = null
                        val entities = fresh.zip(dates).filter { (_, date) -> date.isSuccess }.map { (item, date) ->
                            // Strona artykułu bez daty: tuż za poprzednim wpisem (lista jest od najnowszych) albo przed najstarszym znanym.
                            val published = date.getOrNull() ?: previous?.minusSeconds(60) ?: fallbackDate()
                            previous = published
                            AnnouncementEntity(
                                id = item.url,
                                title = item.title,
                                url = item.url,
                                publishedAtEpochSeconds = published.epochSecond,
                                excerpt = item.excerpt,
                                coverImageUrl = item.imageUrl,
                                fullHtml = null,
                                isRead = false,
                                source = AnnouncementSource.RSS_NEWS.name
                            )
                        }
                        val insert: suspend () -> List<AnnouncementEntity> = {
                            db.withTransaction {
                                // RSS/push may have saved the same article while dates were downloading.
                                // Preserve its bookmark and offline content rather than replacing it.
                                val existing = dao.existingArchiveKeys(entities.map { it.url })
                                val missing = entities.filter { it.url !in existing }
                                dao.upsertAll(missing)
                                missing
                            }
                        }
                        // Stare wpisy z archiwum od razu jako "widziane", pod tą samą blokadą co
                        // powiadomienia: dawniej następna synchronizacja (nawet samych zastępstw)
                        // uznawała je za nowe i powiadamiała o artykułach sprzed miesięcy.
                        val seen = notifications
                        val inserted = if (seen == null) insert() else seen.withNotifyLock {
                            // Strona 1 archiwum to najnowsze wpisy: artykuł opublikowany po ostatnim pobraniu
                            // RSS zostaje "nowy" (powiadomienie przy następnej synchronizacji).
                            val newest = dao.newestEpochSeconds()
                            val rows = insert()
                            val old = rows.filter { newest == null || it.publishedAtEpochSeconds <= newest }
                            if (old.isNotEmpty()) seen.setSeenAnnouncementIds(seen.getSeenAnnouncementIds() + old.map { it.id })
                            rows
                        }
                        added = inserted.size
                        // Zostajemy na tej stronie, ale jeden uszkodzony artykuł nie może zablokować całego archiwum.
                        if (failure != null && ++incompleteAttempts < MAX_PAGE_ATTEMPTS) {
                            nextArchivePage = page
                            if (added == 0) throw failure
                            return@withLock AnnouncementsRepository.OlderResult(added, exhausted = false)
                        }
                    }
                    incompleteAttempts = 0
                    page++
                    nextArchivePage = page
                }
                AnnouncementsRepository.OlderResult(added, exhausted = false)
            }
        }
    }

    private suspend fun fallbackDate(): Instant =
        dao.oldestEpochSeconds()?.let { Instant.ofEpochSecond(it - 60) } ?: Instant.now()

    companion object {
        private const val TAG = "AnnouncementsRepositoryImpl"
        private const val ARCHIVE_PAGE_SIZE = 5
        private const val MAX_PAGES_PER_CALL = 16
        private const val MAX_PAGE_ATTEMPTS = 3
    }
}
