package pl.zse.bydgoszcz.elektron.presentation.setup

import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.model.SyncErrors
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.usecase.ClassSelection
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository

@HiltViewModel
class SetupViewModel @Inject constructor(
    timetableRepo: TimetableRepository,
    private val classSelection: ClassSelection,
    private val coordinator: SyncCoordinator,
    settings: SettingsRepository
) : ViewModel() {

    /** Nazwa klasy sprzed zmiany listy klas na stronie szkoły (nowy rok szkolny); null - pierwszy wybór. */
    val changedFrom: StateFlow<String?> = settings.classListChangedFrom
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val classes: StateFlow<List<SchoolClass>> = timetableRepo.observeClasses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (!_loading.compareAndSet(false, true)) return
        _error.value = null
        viewModelScope.launch {
            try {
                val result = runCatchingCancellable { coordinator.sync(SyncRequest.of(SyncOutcome.SIDEBAR)) }
                val failure = result.exceptionOrNull() ?: result.getOrNull()?.failures?.get(SyncOutcome.SIDEBAR)
                if (failure != null) {
                    _error.value = SyncErrors.userMessage(failure)
                    Log.w(TAG, "Lista klas: synchronizacja nieudana", failure)
                }
            } finally {
                _loading.value = false
            }
        }
    }

    fun selectClass(id: String) = classSelection.select(id)

    companion object { private const val TAG = "SetupViewModel" }
}
