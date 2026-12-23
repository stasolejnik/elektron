package pl.zse.bydgoszcz.elektron.presentation.announcements

import kotlinx.coroutines.flow.distinctUntilChanged
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.repository.NetworkStatus
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnnouncementsViewModel @Inject constructor(
    private val repo: AnnouncementsRepository,
    private val coordinator: SyncCoordinator,
    network: NetworkStatus = NetworkStatus.AlwaysOnline,
    /** Informacje szkoły ze strony zastępstw (null w testach - bez nich). */
    substitutions: SubstitutionsRepository? = null,
    settings: SettingsRepository? = null
) : ViewModel() {

    /**
     * Informacje szkoły na dziś i kolejne dni (np. zamiana sal) - na górze listy, gdy włączone
     * (Ustawienia -> Strona główna, domyślnie tak). Puste dni (sama godzina publikacji) pomijane.
     */
    val notices: StateFlow<List<Pair<LocalDate, SchoolNotice>>> =
        if (substitutions == null || settings == null) MutableStateFlow(emptyList())
        else combine(settings.showNotices, currentDateFlow()
            .flatMapLatest { day -> substitutions.observeNotices(day) }) { show, notices ->
            if (!show) emptyList() else notices.filter { it.value.hasContent }.toList().sortedBy { it.first }
        }.catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private companion object { const val PAGE_SIZE = 10 }

    data class State(
        val items: List<Announcement> = emptyList(),
        val hasMore: Boolean = false,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val loadMoreError: Boolean = false,
        /** Trwa pierwsza synchronizacja — pusta lista to "ładowanie", nie "brak ogłoszeń". */
        val isInitialLoading: Boolean = false,
        val query: String = "",
        val favoritesOnly: Boolean = false,
        val favoriteCount: Int = 0,
        /** Pierwsze dane już są (do tego czasu ekran jest niewidoczny, bez mignięć). */
        val ready: Boolean = false,
        /** Brak internetu: lista z pamięci telefonu, bez dociągania archiwum; ogłoszenie bez pobranej treści pokazuje zapowiedź. */
        val offline: Boolean = false,
        /** Ostatnie pobranie się nie udało - pusta lista nie oznacza wtedy, że szkoła nic nie ogłosiła. */
        val failed: Boolean = false
    ) {
        val isSearching: Boolean get() = query.isNotBlank()
    }

    /** Ogłoszenie z tekstem znormalizowanym raz (a nie przy każdym wciśnięciu klawisza). */
    private data class Indexed(val ann: Announcement, val text: String)
    private data class Selection(val items: List<Indexed>, val saved: List<Indexed>, val query: String,
        val favoriteCount: Int, val searching: Boolean)

    private data class Flags(val loadingMore: Boolean, val error: Boolean, val exhausted: Boolean, val initialPending: Boolean,
        val failed: Boolean)

    // Filtr i długość strony muszą trafić do UI w tej samej emisji.
    private data class Page(val favorites: Boolean, val count: Int = PAGE_SIZE)
    private val page = MutableStateFlow(Page(false))
    private val query = MutableStateFlow("")
    val message = MutableStateFlow<String?>(null)
    private val selectedId = MutableStateFlow<String?>(null)
    val article = selectedId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repo.observeById(id)
            .onStart { emit(null) }
            .catch {
                if (selectedId.compareAndSet(id, null)) {
                    message.value = "Nie udało się odczytać ogłoszenia. Otwórz je ponownie."
                }
                emit(null)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val articleLoading = MutableStateFlow(false)
    val articleError = MutableStateFlow<String?>(null)
    private var articleJob: Job? = null
    private var articleRequest = 0L

    fun consumeMessage(expected: String) { if (message.value == expected) message.value = null }
    fun setFavoritesOnly(value: Boolean) {
        if (page.value.favorites != value) page.value = Page(value)
    }
    val clearingFavorites = MutableStateFlow(false)
    fun clearFavorites() {
        if (clearingFavorites.value) return
        clearingFavorites.value = true
        viewModelScope.launch {
            try {
                runCatchingCancellable { repo.clearFavorites() }
                    .onSuccess { count -> message.value = if (count == 0) "Brak ogłoszeń do usunięcia z ulubionych."
                        else "Usunięto wszystkie zakładki ($count). Ogłoszenia i pobrana treść pozostały." }
                    .onFailure { message.value = "Nie udało się usunąć ulubionych. ${SyncErrors.userMessage(it)}" }
            } finally { clearingFavorites.value = false }
        }
    }
    fun closeArticle() { articleRequest++; articleJob?.cancel(); selectedId.value = null; articleLoading.value = false; articleError.value = null }
    fun openArticle(id: String, force: Boolean = false) {
        val request = ++articleRequest
        articleJob?.cancel()
        selectedId.value = id
        articleError.value = null
        articleLoading.value = true
        articleJob = viewModelScope.launch {
            try {
                runCatchingCancellable { if (force) repo.refreshFullArticle(id) else repo.loadFullArticle(id) }.getOrElse { Result.failure(it) }.onFailure { if (request == articleRequest) articleError.value = SyncErrors.userMessage(it) }
            } finally { if (request == articleRequest) articleLoading.value = false }
        }
    }
    fun toggleFavorite(id: String) {
        if (clearingFavorites.value) return
        viewModelScope.launch {
            val favorite = runCatchingCancellable {
                repo.toggleFavorite(id)
                repo.observeById(id).first()?.isFavorite == true
            }.onFailure { message.value = "Nie udało się zmienić ulubionych. ${SyncErrors.userMessage(it)}" }
                .getOrNull() ?: return@launch
            if (favorite) {
                val saved = runCatchingCancellable { repo.loadFullArticle(id).getOrThrow() }.isSuccess
                if (!saved && runCatchingCancellable { repo.observeById(id).first()?.isFavorite == true }.getOrDefault(true)) {
                    message.value = "Dodano do ulubionych, ale nie pobrano treści offline. Otwórz ogłoszenie, żeby spróbować ponownie."
                }
            }
        }
    }

    private val indexed = repo.observeAll().distinctUntilChanged().map { list ->
        val all = list.map { Indexed(it, SearchText.normalize(it.title + " " + (it.excerpt ?: ""))) }
        all to all.filter { it.ann.isFavorite }
    }

    // Zmiana sieci, postępu czy liczby widocznych kart nie wymaga ponownego
    // wyszukiwania we wszystkich ogłoszeniach.
    private val selection = combine(indexed, query) { (all, saved), q ->
        val words = SearchText.normalize(q).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) Selection(all, saved, q, saved.size, false)
        else {
            val found = all.filter { ix -> words.all { it in ix.text } }
            Selection(found, found.filter { it.ann.isFavorite }, q, saved.size, true)
        }
    }
    private val refreshing = MutableStateFlow(false)
    private val loadingMore = MutableStateFlow(false)
    private val loadMoreError = MutableStateFlow(false)
    /** Archiwum strony szkoły się skończyło — nie ma już czego dociągać. */
    private val archiveExhausted = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            repo.archiveGeneration.collect {
                archiveExhausted.value = false
                loadMoreError.value = false
                page.value = Page(page.value.favorites)
            }
        }
    }

    val state: StateFlow<State> = combine(
        selection,
        network.online,
        page,
        refreshing,
        combine(loadingMore, loadMoreError, archiveExhausted, coordinator.initialSyncPending,
            coordinator.observeSourceError(SyncOutcome.ANNOUNCEMENTS)) { l, e, x, p, failure ->
            Flags(l, e, x, p, failure != null)
        }
    ) { (found, saved, q, favoriteCount, searching), online, (favorites, count), refresh, flags ->
        val all = if (favorites) saved else found
        val offline = !online
        val loading = !favorites && flags.loadingMore
        val error = !favorites && !offline && flags.error
        val exhausted = flags.exhausted
        val items = (if (searching) all else all.take(count)).map { it.ann }
        State(
            items = items,
            // "Pokaż więcej" jest dostępne, dopóki są wpisy w bazie ALBO archiwum strony
            // (dawniej przycisk znikał po wyczerpaniu kilkudziesięciu wpisów z RSS).
            // Przy wyszukiwaniu: dopóki archiwum się nie skończyło (szukaj w starszych).
            // Offline: tylko to, co jest w bazie (archiwum szkoły wymaga internetu).
            hasMore = if (favorites || offline) !searching && all.size > count else if (searching) !exhausted else all.size > count || !exhausted,
            offline = offline,
            favoritesOnly = favorites,
            favoriteCount = favoriteCount,
            query = q,
            isRefreshing = refresh,
            isLoadingMore = loading,
            loadMoreError = error,
            isInitialLoading = !favorites && flags.initialPending,
            failed = flags.failed,
            ready = true
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    /** Bieżący tekst wyszukiwania (bez czekania na przefiltrowaną listę). */
    val queryText: String get() = query.value
    fun setQuery(q: String) { query.value = q }

    fun loadMore() {
        // Ulubione są lokalne: nie czekają na pobieranie archiwum rozpoczęte w innej zakładce.
        val requestedPage = page.value
        if (requestedPage.favorites || state.value.offline) {
            page.value = requestedPage.copy(count = requestedPage.count + PAGE_SIZE)
            return
        }
        if (loadingMore.value) return
        loadingMore.value = true
        val shown = state.value.items.size
        val requestedQuery = query.value
        val searching = SearchText.normalize(requestedQuery).isNotBlank()
        viewModelScope.launch {
            try {
                val requestedGeneration = repo.archiveGeneration.first()
                val inDb = repo.count()
                // Przy wyszukiwaniu przeszukana jest już cała baza — od razu sięgamy do archiwum.
                if (!searching && inDb > shown) {
                    if (repo.archiveGeneration.first() == requestedGeneration && page.value === requestedPage && query.value == requestedQuery)
                        page.value = requestedPage.copy(count = shown + PAGE_SIZE)
                    return@launch
                }
                // Baza wyczerpana — starsze wpisy z archiwum strony szkoły.
                if (state.value.offline) return@launch
                loadMoreError.value = false
                repo.loadOlder()
                    .onSuccess { r ->
                        if (repo.archiveGeneration.first() != requestedGeneration) return@onSuccess
                        if (r.exhausted && r.added == 0) archiveExhausted.value = true
                        if (page.value === requestedPage && query.value == requestedQuery) {
                            if (r.added == 0) message.value = if (r.exhausted) "Koniec archiwum ogłoszeń."
                                else "Sprawdzone wpisy są już na liście. Możesz szukać dalej."
                            else if (searching) message.value = "Przeszukano kolejne ogłoszenia."
                        }
                        // Przy wyszukiwaniu [shown] to liczba wyników - bez maxOf lista główna po wyczyszczeniu
                        // wyszukiwania skracała się (np. z 40 do 17 wpisów).
                        if (page.value === requestedPage && query.value == requestedQuery)
                            page.value = requestedPage.copy(count = maxOf(requestedPage.count, shown + maxOf(r.added, PAGE_SIZE)))
                    }
                    .onFailure { if (repo.archiveGeneration.first() == requestedGeneration) loadMoreError.value = true }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { loadMoreError.value = true }
            finally {
                loadingMore.value = false
            }
        }
    }

    fun refresh() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                // Przez koordynator (markLoaded, powiadomienia, widżety - tam). Komunikatu o planie
                // i zastępstwach odświeżenie samych ogłoszeń nie rusza.
                repo.resetArchive()
                val outcome = coordinator.sync(SyncRequest.of(SyncOutcome.ANNOUNCEMENTS))
                outcome.failures[SyncOutcome.ANNOUNCEMENTS]?.let {
                    message.value = "Nie udało się odświeżyć ogłoszeń. ${SyncErrors.userMessage(it)}"
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message.value = "Nie udało się odświeżyć ogłoszeń. ${SyncErrors.userMessage(e)}" }
            finally {
                // Dawniej bez try/finally — wyjątek zostawiał wieczny spinner odświeżania.
                refreshing.value = false
            }
        }
    }

}
