package pl.zse.bydgoszcz.elektron.presentation.subjects

import pl.zse.bydgoszcz.elektron.presentation.announcements.SearchText
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** Ustawienia planu: przedmioty klasy i nauczyciele wybranych grup. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    timetableRepo: TimetableRepository,
    private val widgetUpdater: WidgetUpdater
) : ViewModel() {

    data class Item(val key: String, val style: SubjectStyle, val code: String? = null) {
        val searchText = SearchText.normalize(listOfNotNull(key, style.name, code).joinToString(" "))
    }

    class TeacherDirectory(
        personal: List<String> = emptyList(),
        school: List<Teacher> = emptyList(),
        aliases: TeacherAliases = TeacherAliases()
    ) {
        private val codes = school.mapNotNull { teacher ->
            TeacherAliases.schoolName(teacher.fullName)?.let { it to teacher.code }
        }.toMap()
        private val own = personal.toSet()
        val all = (own + codes.keys).map { Item(it, SubjectStyle(aliases.names[it]), codes[it]) }
            .sortedWith(compareBy({ it.key.substringAfter(' ').lowercase() }, { it.key }))
        private val mine = all.filter { it.key in own }

        fun matching(query: String): List<Item> {
            val text = SearchText.normalize(query)
            if (text.isEmpty()) return mine
            val words = text.split(' ')
            return all.filter { item -> words.all { it in item.searchText } }
                .sortedByDescending { it.code?.equals(text, ignoreCase = true) == true }
        }
    }

    data class State(
        val loading: Boolean = true,
        val items: List<Item> = emptyList(),
        val teachers: TeacherDirectory = TeacherDirectory(),
        val classId: String? = null
    )

    // Zmiana klasy przełącza razem plan i grupy. Nazwy przedmiotów nadal dotyczą wszystkich grup.
    private data class Catalog(val classId: String?, val subjects: List<String>, val teachers: List<String>)

    private val catalog = combine(settings.selectedClassId, currentDateFlow()) { cid, day -> cid to day }
        .flatMapLatest { (cid, day) ->
            if (cid == null) flowOf(Catalog(null, emptyList(), emptyList()))
            else combine(
                timetableRepo.observeLessons(cid, day.with(java.time.DayOfWeek.MONDAY), day.plusDays(28)),
                settings.groupSelections(cid)
            ) { lessons, groups ->
                val subjects = lessons.asSequence().flatMap { it.groups.asSequence() }
                    .mapNotNull { SubjectStyles.key(it.subject) }.distinct().sortedBy { it.lowercase() }
                Catalog(cid, subjects.toList(), TeacherAliases.teachers(lessons, groups))
            }
        }.distinctUntilChanged()

    val teacherQuery = MutableStateFlow("")

    val state: StateFlow<State> = combine(
        catalog, settings.subjectStyles, settings.teacherAliases, timetableRepo.observeTeachers().distinctUntilChanged()
    ) { base, styles, aliases, directory ->
        State(
            loading = false, classId = base.classId,
            items = base.subjects.map { Item(it, styles[it] ?: SubjectStyle()) },
            teachers = TeacherDirectory(base.teachers, directory, aliases)
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    val saveError = MutableStateFlow<String?>(null)
    val saving = MutableStateFlow(false)
    fun save(key: String, name: String?, color: Long?, teacher: Boolean = false, onSaved: () -> Unit = {}) {
        if (saving.value) return
        saving.value = true; saveError.value = null
        viewModelScope.launch {
            try {
                runCatchingCancellable {
                    if (teacher) settings.setTeacherAlias(key, name)
                    else settings.setSubjectStyle(key, SubjectStyle(SubjectStyles.cleanName(name, key), color))
                }.onSuccess { widgetUpdater.requestUpdate(); onSaved() }
                    .onFailure { saveError.value = "Nie udało się zapisać. Spróbuj ponownie." }
            } finally { saving.value = false }
        }
    }
}
