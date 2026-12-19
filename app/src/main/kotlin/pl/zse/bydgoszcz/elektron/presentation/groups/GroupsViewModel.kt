package pl.zse.bydgoszcz.elektron.presentation.groups

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import androidx.lifecycle.SavedStateHandle

/**
 * Wybór grup zajęciowych dla wybranej klasy. Przedmioty z podziałem wykrywane są
 * z planu zapisanego w bazie (sync planu zapisuje szablon na 4 tygodnie).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GroupsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val timetableRepo: TimetableRepository,
    notificationsRepo: NotificationsRepository,
    private val coordinator: SyncCoordinator,
    private val widgetUpdater: WidgetUpdater,
    private val savedState: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    enum class Status { LOADING, READY, NO_GROUPS, FAILED }

    data class State(
        val classId: String? = null,
        val className: String? = null,
        val status: Status = Status.LOADING,
        val subjects: List<LessonGroups.DividedSubject> = emptyList(),
        val selections: Map<String, String> = emptyMap(),
        val retrying: Boolean = false,
        /** Są niezapisane zmiany (szkic w Ustawieniach). */
        val hasChanges: Boolean = false,
        /** Pierwsze dane już są (do tego czasu ekran jest niewidoczny, bez mignięć). */
        val ready: Boolean = false
    )

    val saving = MutableStateFlow(false)
    val saveError = MutableStateFlow<String?>(null)
    private val retrying = MutableStateFlow(false)

    /**
     * Niezapisane zmiany: przedmiot -> wybór (null = wszystkie grupy). Wybory trafiają tu,
     * a do ustawień dopiero po "Zapisz" / "Dalej"; "Anuluj" czyści szkic. ViewModel żyje
     * dłużej niż ekran (nakładka w Ustawieniach); szkic przetrwa odtworzenie ekranu,
     * a nowa sesja po zapisie/anulowaniu zaczyna od zapisanych wyborów.
     */
    private data class Draft(val classId: String?, val choices: Map<String, String?>)
    private val draft = MutableStateFlow(Draft(savedState["group_editor_class"],
        savedState.get<HashMap<String, String?>>("group_draft") ?: emptyMap()))

    private fun setDraft(value: Map<String, String?>, classId: String? = state.value.classId) {
        draft.value = Draft(classId, value)
        savedState["group_draft"] = HashMap(value)
        savedState["group_editor_class"] = classId
    }

    private data class Inputs(
        val classId: String?,
        val className: String?,
        val hasLessons: Boolean,
        val subjects: List<LessonGroups.DividedSubject>,
        val selections: Map<String, String>
    )

    // Zakres od bieżącej daty (ViewModel żyje przez cały czas działania aplikacji).
    private val inputs = combine(settings.selectedClassId, currentDateFlow()) { cid, day -> cid to day }.flatMapLatest { (cid, day) ->
        if (cid == null) flowOf(Inputs(null, null, false, emptyList(), emptyMap()))
        else combine(
            timetableRepo.observeLessons(cid, day.minusDays(7), day.plusDays(28)).distinctUntilChanged().map { lessons ->
                Inputs(cid, lessons.firstOrNull()?.className, lessons.isNotEmpty(), LessonGroups.detect(lessons), emptyMap())
            },
            settings.groupSelections(cid)
        ) { input, selections -> input.copy(selections = selections) }
    }

    val state: StateFlow<State> = combine(
        inputs,
        notificationsRepo.observeLoadedResources(),
        coordinator.isSyncing,
        retrying,
        draft
    ) { inp, loaded, pending, retry, pendingChanges ->
        // Zmiana klasy dociera przed LaunchedEffect ekranu. Nie pokazuj nawet przez
        // jedną klatkę szkicu poprzedniej klasy w planie nowej.
        val changes = if (pendingChanges.classId == inp.classId) pendingChanges.choices else emptyMap()
        val selections = merge(inp.selections, changes)
        val subjects = inp.subjects
        val status = when {
            inp.hasLessons && subjects.isEmpty() -> Status.NO_GROUPS
            inp.hasLessons -> Status.READY
            pending || retry -> Status.LOADING
            "timetable" in loaded -> Status.NO_GROUPS   // plan pobrany, ale pusty
            else -> Status.FAILED
        }
        State(
            classId = inp.classId,
            className = inp.className,
            status = status,
            subjects = subjects,
            selections = selections,
            retrying = retry,
            hasChanges = selections != inp.selections,
            ready = true
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    private fun merge(saved: Map<String, String>, changes: Map<String, String?>): Map<String, String> {
        if (changes.isEmpty()) return saved
        val out = saved.toMutableMap()
        changes.forEach { (subject, choice) -> if (choice == null) out.remove(subject) else out[subject] = choice }
        return out
    }

    /** Otwarcie ekranu: zaczynamy od zapisanych wyborów. */
    fun startEditing(classId: String? = state.value.classId) {
        if (classId == null || savedState.get<String>("group_editor_class") == classId) return
        setDraft(emptyMap(), classId)
        saveError.value = null
    }

    private fun currentChoices() = draft.value.takeIf { it.classId == state.value.classId }?.choices.orEmpty()

    /** choice == null: pokazuj wszystkie grupy; LessonGroups.NONE: nie chodzę. */
    fun setChoice(subject: String, choice: String?) {
        if (saving.value) return
        setDraft(currentChoices() + (subject to choice))
    }

    /**
     * Szybki wybór dla całego typu podziału (np. "1/2" dla wszystkich przedmiotów dzielonych
     * na 2 grupy). [option] == null -> "Wszystkie".
     */
    fun applyDivision(key: String, option: String?) {
        if (saving.value) return
        setDraft(currentChoices() + LessonGroups.applyDivision(state.value.subjects, key, option))
    }

    /** Zapisuje szkic (Zapisz w Ustawieniach, Dalej przy pierwszym uruchomieniu). */
    private suspend fun commit() {
        val cid = settings.selectedClassId.first() ?: error("Nie wybrano klasy")
        check(savedState.get<String>("group_editor_class") == cid) { "Klasa zmieniła się podczas edycji" }
        val changes = draft.value.choices
        settings.saveGroupChoices(cid, changes)
        setDraft(emptyMap(), null)
        widgetUpdater.requestUpdate()
    }

    /** Anuluj: odrzuca niezapisane zmiany. */
    fun cancel(onDone: () -> Unit = {}) {
        if (saving.value) return
        setDraft(emptyMap(), null)
        onDone()
    }

    fun retry() {
        if (retrying.value) return
        retrying.value = true
        viewModelScope.launch {
            try {
                if (settings.selectedClassId.first() == null) return@launch
                // Przez koordynator: komunikat, "loaded", przypomnienia i widżety - tam.
                coordinator.sync(SyncRequest.of(SyncOutcome.TIMETABLE))
            } finally {
                retrying.value = false
            }
        }
    }

    /** Zamyka krok konfiguracji grup dla bieżącej klasy. */
    fun finish(onDone: () -> Unit = {}) {
        if (saving.value) return
        saving.value = true; saveError.value = null
        viewModelScope.launch {
            try {
                runCatchingCancellable { commit() }
                    .onSuccess { onDone() }
                    .onFailure { saveError.value = "Nie udało się zapisać grup. Twoje zmiany pozostały; spróbuj ponownie." }
            } finally { saving.value = false }
        }
    }
}
