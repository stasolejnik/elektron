package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.flowOf

/**
 * Emituje co [periodMs] — do przeliczania stanu zależnego od aktualnej godziny
 * ("Trwa teraz", "Za X min", ukrywanie minionych zastępstw). Bez tego stan liczył się
 * tylko przy zmianie danych w bazie i przy otwartym ekranie stał w miejscu.
 * Używany w combine() z SharingStarted.WhileSubscribed — nie tyka, gdy ekran niewidoczny.
 */
// Równo z pełną minutą (dawniej co 30 s od dowolnej chwili): stan zmienia się co minutę, więc
// dwa razy mniej przeliczeń przy otwartym ekranie, a "Za X min" nie spóźnia się do 30 s.
// Zmiana symulowanego czasu (tryb dewelopera) przelicza stan od razu.
@OptIn(ExperimentalCoroutinesApi::class)
fun minuteTicker(periodMs: Long = 60_000L): Flow<Unit> = AppClock.offsetMs.flatMapLatest {
    flow {
        while (true) {
            emit(Unit)
            delay(periodMs - AppClock.millis() % periodMs)
        }
    }
}

/**
 * Bieżąca data — emituje nową wartość po północy. ViewModele sekcji żyją przez cały czas
 * działania aplikacji (sekcje są stronami pagera), więc zakresy dat liczone raz przy
 * utworzeniu ("od dziś do +21 dni") po kilku dniach w pamięci byłyby nieaktualne.
 */
fun currentDateFlow(): Flow<LocalDate> =
    minuteTicker(60_000L).map { AppClock.today() }.distinctUntilChanged()

/**
 * Aktualna data i godzina dla UI ("zostało X min", "Za X min"), odświeżane równo z pełną
 * [periodMs] (pełna minuta) - i OD RAZU przy każdym powrocie na ekran (STARTED). Dawniej zegar tykał tylko co
 * 30 s: po powrocie do aplikacji, która została w tle na planie, widniał stary czas.
 * W tle nie tyka (oszczędność baterii).
 */
@Composable
fun rememberNow(periodMs: Long = 60_000L): State<LocalDateTime> {
    val visible = LocalScreenVisible.current
    val owner = LocalLifecycleOwner.current
    val offset by AppClock.offsetMs.collectAsState()
    val now = remember(owner, periodMs, visible, offset) {
        mutableStateOf(AppClock.now())
    }
    LaunchedEffect(owner, periodMs, visible, offset) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (visible) while (true) {
                now.value = AppClock.now()
                delay(periodMs - AppClock.millis() % periodMs)
            }
        }
    }
    return now
}

/** Sąsiednie strony pagera przygotowują dane, ale nie potrzebują tykającego zegara. */
val LocalScreenVisible = staticCompositionLocalOf { true }

@OptIn(ExperimentalCoroutinesApi::class)
fun visibleMinuteTicker(visible: Flow<Boolean>): Flow<Unit> =
    visible.flatMapLatest { if (it) minuteTicker() else flowOf(Unit) }
