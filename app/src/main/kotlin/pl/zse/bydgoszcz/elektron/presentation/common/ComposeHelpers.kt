package pl.zse.bydgoszcz.elektron.presentation.common

import android.content.ClipData
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
