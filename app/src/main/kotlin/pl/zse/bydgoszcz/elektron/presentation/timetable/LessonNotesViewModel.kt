package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.work.NoteReminderScheduler
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.work.LiveLessonScheduler
import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.Job

@HiltViewModel
class LessonNotesViewModel @Inject constructor(
    private val repository: LessonNotesRepository,
    private val scheduler: NoteReminderScheduler,
    private val widgetUpdater: WidgetUpdater,
    private val savedState: SavedStateHandle,
    private val timetable: TimetableRepository,
    private val settings: SettingsRepository,
    /** Powiadomienie na żywo pokazuje notatkę trwającej albo następnej lekcji. */
    private val liveLessons: LiveLessonScheduler? = null
) : ViewModel() {
    data class State(val notes: List<LessonNote> = emptyList(), val enabled: Boolean = false,
        val timing: NoteReminderSettings = NoteReminderSettings(),
        val ready: Boolean = false, val error: Boolean = false, val retention: NoteRetention = NoteRetention.FOREVER)
    val state = combine(repository.notes, repository.remindersEnabled, repository.reminderTiming, repository.retention) {
            notes, enabled, timing, retention ->
        State(notes, enabled, timing, ready = true, retention = retention)
    }
        .catch { emit(State(ready = true, error = true)) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())
    val error = MutableStateFlow<String?>(null)
    val editorLesson = MutableStateFlow<Lesson?>(null)
    val editorText = MutableStateFlow(savedState.get<String>("editor_text").orEmpty())
    val editorAvailable = MutableStateFlow(false)
    val orphanedDraft = MutableStateFlow(false)
    private var editorJob: Job? = null
    private fun observeEditor(lesson: Lesson) {
        editorJob?.cancel()
        editorJob = viewModelScope.launch {
            combine(timetable.observeLessons(lesson.classId, lesson.date, lesson.date), settings.groupSelections(lesson.classId), settings.selectedClassId) { raw, groups, selectedClass ->
                if (selectedClass == lesson.classId) LessonGroups.filter(raw, groups).firstOrNull { it.number == lesson.number } else null
            }.catch { error.value = "Nie udało się odświeżyć lekcji. Szkic pozostaje zapisany." }
                .collect { current ->
                    if (current != null) {
                        if (!editorAvailable.value) error.value = null
                        editorAvailable.value = true
                        editorLesson.value = current
                    } else {
                        editorAvailable.value = false
                        error.value = "Lekcja nie jest już w Twoim planie. Skopiuj szkic przed zamknięciem; zapisane notatki pozostają w bibliotece."
                    }
                }
        }
    }
    init {
        val classId = savedState.get<String>("editor_class")
        val date = savedState.get<Long>("editor_date")?.let(LocalDate::ofEpochDay)
        val number = savedState.get<Int>("editor_number")
        if (classId != null && date != null && number != null) viewModelScope.launch {
            runCatchingCancellable { timetable.getLessonsOnce(classId, date, date).firstOrNull { it.number == number } }
                .onSuccess { editorLesson.value = it; orphanedDraft.value = it == null; it?.let(::observeEditor) }
                .onFailure { orphanedDraft.value = true; error.value = "Nie udało się odtworzyć edytowanej lekcji. Szkic został zachowany." }
        }
    }
    fun editText(text: String) { editorText.value = text; savedState["editor_text"] = text }
    fun openEditor(lesson: Lesson) {
        val sameDraft = savedState.get<String>("editor_class") == lesson.classId &&
            savedState.get<Long>("editor_date") == lesson.date.toEpochDay() && savedState.get<Int>("editor_number") == lesson.number
        if (!sameDraft) {
            val note = state.value.notes.firstOrNull { it.key == LessonNote.key(lesson) }
            editText(note?.text.orEmpty())
            savedState["editor_revision"] = note?.revision ?: 0L
        }
        savedState["editor_class"] = lesson.classId
        savedState["editor_date"] = lesson.date.toEpochDay()
        savedState["editor_number"] = lesson.number
        error.value = null; orphanedDraft.value = false; editorAvailable.value = false
        editorLesson.value = lesson
        observeEditor(lesson)
    }
    fun closeEditor() {
        editorJob?.cancel(); editorJob = null
        editorLesson.value = null; editorText.value = ""; editorAvailable.value = false; orphanedDraft.value = false; error.value = null
        listOf("editor_class", "editor_date", "editor_number", "editor_text", "editor_revision").forEach { savedState.remove<Any>(it) }
    }
    val saving = MutableStateFlow(false)
    val settingsError = MutableStateFlow<String?>(null)
    fun save(lesson: Lesson, text: String, onSaved: () -> Unit) {
        if (saving.value || !state.value.ready || state.value.error) return
        val revision = savedState.get<Long>("editor_revision") ?: 0L
        saving.value = true; error.value = null
        viewModelScope.launch {
            try {
                runCatchingCancellable {
                    check(settings.selectedClassId.first() == lesson.classId)
                    val latest = LessonGroups.filter(timetable.getLessonsOnce(lesson.classId, lesson.date, lesson.date),
                        settings.groupSelections(lesson.classId).first()).firstOrNull { it.number == lesson.number }
                        ?: error("Lekcja nie jest już w planie")
                    repository.save(LessonNote(latest.classId, latest.date, latest.number, LessonNote.subject(latest), text, 0), revision)
                }
                    .onSuccess { scheduler.requestReschedule(); liveLessons?.requestReschedule(); widgetUpdater.requestUpdate(); onSaved() }
                    .onFailure {
                        error.value = if (it is LessonNotesRepository.NoteChangedException)
                            "Notatka zmieniła się od otwarcia. Skopiuj szkic i otwórz ją ponownie."
                        else "Nie udało się zapisać notatki. Spróbuj ponownie."
                    }
            } finally { saving.value = false }
        }
    }
    fun delete(note: LessonNote, onDeleted: () -> Unit) {
        if (saving.value) return
        val inEditor = editorLesson.value?.let { LessonNote.key(it) } == note.key
        val revision = if (inEditor) savedState.get<Long>("editor_revision") ?: 0L else note.revision
        saving.value = true; error.value = null
        viewModelScope.launch {
            try {
                runCatchingCancellable { repository.delete(note.key, revision) }
                    .onSuccess { scheduler.requestReschedule(); liveLessons?.requestReschedule(); widgetUpdater.requestUpdate(); onDeleted() }
                    .onFailure {
                        error.value = if (it is LessonNotesRepository.NoteChangedException)
                            "Notatka zmieniła się. Sprawdź aktualną treść przed usunięciem."
                        else "Nie udało się usunąć notatki."
                    }
            } finally { saving.value = false }
        }
    }
    fun setRetention(value: NoteRetention) = viewModelScope.launch {
        runCatchingCancellable { repository.setRetention(value) }
            .onFailure { settingsError.value = "Nie udało się zmienić automatycznego usuwania notatek." }
    }
    fun setReminders(enabled: Boolean) = viewModelScope.launch {
        runCatchingCancellable { repository.setReminders(enabled) }
            .onSuccess { scheduler.requestReschedule() }
            .onFailure { settingsError.value = "Nie udało się zmienić przypomnień o notatkach." }
    }
    fun setReminderTiming(value: NoteReminderSettings) = viewModelScope.launch {
        runCatchingCancellable { repository.setReminderTiming(value) }
            .onSuccess { scheduler.requestReschedule() }
            .onFailure { settingsError.value = "Nie udało się zapisać czasu przypomnień o notatkach." }
    }
    fun refreshReminders() { scheduler.requestReschedule() }
    fun clearError() { error.value = null }
}
