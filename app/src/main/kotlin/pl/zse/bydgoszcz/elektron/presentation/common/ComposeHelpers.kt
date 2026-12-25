package pl.zse.bydgoszcz.elektron.presentation.common

import android.content.ClipData
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Kopiowanie tekstu do schowka. Schowek Compose ma teraz zawieszające API, więc zapis idzie w korutynie
 * ekranu; zwrócona funkcja nadaje się wprost do onClick. UNDISPATCHED: zapis kończy się jeszcze w onClick,
 * zanim przycisk zamknie okno (np. "Zgłoś przez e-mail") i anuluje korutyny ekranu.
 */
@Composable
internal fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text -> scope.launch(start = CoroutineStart.UNDISPATCHED) { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("eLektron", text))) } }
    }
}

/**
 * Arkusz od razu w pełni rozwinięty, bez stanu połowicznego (dawniej `rememberModalBottomSheetState(skipPartiallyExpanded = true)`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberExpandedSheetState(confirmValueChange: (SheetValue) -> Boolean = { true }): SheetState =
    rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = confirmValueChange
    )

/**
 * Stan listy, która zaczyna się od wiadomości, np. o nieudanym odświeżeniu ([messages] po kolei, null - nie ma jej).
 * Lista trzyma się elementu, który był na górze, więc nowa wiadomość trafiała nad widoczną część: po pociągnięciu Startu
 * bez internetu nie było widać żadnej odpowiedzi. Teraz pokazuje się od razu, a przewinięta lista zostaje na miejscu.
 */
@Composable
internal fun rememberMessageListState(vararg messages: Any?): LazyListState {
    val state = rememberLazyListState()
    val shown = messages.filterNotNull()
    LaunchedEffect(shown) {
        if (shown.isNotEmpty() && state.isAtTop(messages.size)) state.requestScrollToItem(0)
    }
    return state
}

/** Uczeń widzi początek listy. Nowe wiadomości (najwyżej [messages]) mogły już zmienić numer elementu, który ma na górze. */
internal fun LazyListState.isAtTop(messages: Int): Boolean = firstVisibleItemIndex <= messages && firstVisibleItemScrollOffset == 0

/**
 * Treść, za którą można pociągnąć arkusz albo kółko odświeżania - ale tylko palcem. Czytnik ekranu, klawiatura i mysz też
 * przewijają, a reszty takiego ruchu nikt potem nie "puszcza". Dawniej arkusz zostawał po nim za dolną krawędzią: niewidoczny,
 * zasłaniał ekran i nie zamykał go przycisk Wstecz, a kółko odświeżania stało na środku ekranu.
 */
@Composable
internal fun Modifier.pulledByFinger(): Modifier {
    val finger = remember { FingerOnly() }
    return nestedScroll(finger).pointerInput(finger) { with(finger) { watch() } }
}

private class FingerOnly : NestedScrollConnection {
    private var down = false

    suspend fun PointerInputScope.watch() {
        awaitPointerEventScope { while (true) down = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed } }
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (down || source != NestedScrollSource.UserInput) Offset.Zero else available
}
