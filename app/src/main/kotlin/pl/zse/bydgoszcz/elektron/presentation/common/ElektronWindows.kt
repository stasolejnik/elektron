package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassOptics
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalDockInset
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalGlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalOverScreen
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glass
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassShadow
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassSheet
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Glass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.GlassTheme
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

// Okna aplikacji: dialog, menu, arkusz i komunikat na dole. W zwykłym wyglądzie to elementy Material bez zmian,
// w motywie "Szkło" - szyby, przez które widać rozmyty ekran.

/** Długa lista (np. klas) zostawia wolne miejsce nad i pod szklanym oknem; na niskim ekranie okno bierze całą wysokość. */
@Composable
private fun dialogHeight(): Dp {
    val pixels = LocalWindowInfo.current.containerSize.height
    val height = with(LocalDensity.current) { pixels.toDp() }
    return if (height >= 700.dp) height - 144.dp else Dp.Unspecified
}

/**
 * Okno z pytaniem albo wyborem. Przyciski: [ElektronTextButton]. Zwykły tekst w oknie to [DialogText]; dłuższa treść ma
 * własne przewijanie, bo przy dużych literach i w poziomie okno jest od niej niższe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null
) {
    val glass = LocalGlass.current
    // Czytnik ekranu przechodzi do tytułu okna jak do tytułu ekranu.
    val header: @Composable (() -> Unit)? = title?.let { { Box(Modifier.semantics(mergeDescendants = true) { heading() }) { it() } } }
    if (glass == null) {
        AlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, title = header, text = text)
        return
    }
    val backdrop = LocalGlassBackdrop.current
    BasicAlertDialog(onDismissRequest, modifier.heightIn(max = dialogHeight())) {
        SofterDim(glass)
        GlassWindowPane(glass, backdrop) {
            // Przyciski sięgają bliżej krawędzi okna niż tekst - kapsułki są współśrodkowe z jego rogami.
            Column(Modifier.padding(16.dp)) {
                header?.let {
                    Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), it)
                    }
                }
                text?.let {
                    Box(Modifier.weight(1f, fill = false).padding(horizontal = 8.dp)) { ProvideTextStyle(MaterialTheme.typography.bodyMedium, it) }
                }
                GlassDialogButtons(Modifier.padding(top = 20.dp), other = dismissButton, main = confirmButton)
            }
        }
    }
}

/** Zwykły tekst okna. Przewija się, gdy cały się nie mieści (największe litery, telefon w poziomie) - dawniej był ucięty. */
@Composable
fun DialogText(text: String) = Text(text, Modifier.verticalScroll(rememberScrollState()))

/** Kilka przycisków w jednym miejscu okna: w zwykłym wyglądzie obok siebie, w szklanym każdy jest osobną kapsułką. */
@Composable
fun DialogButtons(content: @Composable () -> Unit) {
    if (LocalGlass.current == null) FlowRow { content() } else content()
}

/**
 * Przyciski szklanego okna: równe kapsułki obok siebie, a gdy napisy się nie mieszczą (duże litery, trzy przyciski) -
 * jedna pod drugą, z główną na górze. Jedyny przycisk okna ("Zamknij", "Anuluj") nie jest wyróżniony akcentem.
 */
@Composable
private fun GlassDialogButtons(modifier: Modifier, other: (@Composable () -> Unit)?, main: @Composable () -> Unit) {
    Layout(contents = listOf(
        { CompositionLocalProvider(LocalDialogSlot provides DialogSlot.OTHER) { other?.invoke() } },
        { CompositionLocalProvider(LocalDialogSlot provides if (other == null) DialogSlot.OTHER else DialogSlot.MAIN, content = main) }
    ), modifier = modifier) { (others, mains), constraints ->
        val count = others.size + mains.size
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val share = if (count == 0) width else (width - gap * (count - 1)) / count
        if ((others + mains).all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }) {
            val row = (others + mains).map { it.measure(Constraints(minWidth = share, maxWidth = share)) }
            layout(width, row.maxOfOrNull { it.height } ?: 0) {
                row.forEachIndexed { index, button -> button.placeRelative(index * (share + gap), 0) }
            }
        } else {
            val column = (mains + others.reversed()).map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
            val between = 8.dp.roundToPx()
            layout(width, column.sumOf { it.height } + between * (count - 1)) {
                var y = 0
                column.forEach { it.placeRelative(0, y); y += it.height + between }
            }
        }
    }
}

/** Powierzchnia własnego okna (raport błędu, wybór na cały ekran): zwykła karta albo szyba. */
@Composable
fun ElektronWindowSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    if (glass == null) {
        Surface(modifier, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, content = content)
        return
    }
    SofterDim(glass)
    Box(modifier) { GlassWindowPane(glass, LocalGlassBackdrop.current, content) }
}

@Composable
private fun GlassWindowPane(glass: Glass, backdrop: GlassBackdrop?, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    val shade = if (glass.dark) 0.3f else 0f
    Box(Modifier.fillMaxWidth().glass(glass, backdrop, shape, glass.window, GlassOptics.WINDOW, dim = { shade }).clip(shape)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { GlassPane(glass, content) }
    }
}

/** Odstęp nad i pod napisem w menu: przy dużych literach pozycje mają dwie linie i dawniej zlewały się w jeden tekst. */
internal val MENU_ITEM_PADDING = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** Menu rozwijane spod przycisku. */
@Composable
fun ElektronMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val glass = LocalGlass.current
    if (glass == null) {
        DropdownMenu(expanded, onDismissRequest, content = content)
        return
    }
    DropdownMenu(expanded, onDismissRequest,
        modifier = Modifier.glass(glass, LocalGlassBackdrop.current, GLASS_MENU, glass.window, GlassOptics.WINDOW),
        offset = DpOffset(0.dp, 6.dp), shape = GLASS_MENU, containerColor = Color.Transparent, shadowElevation = 8.dp) {
        GlassPane(glass) { content() }
    }
}

/** Arkusz wysuwany od dołu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    dragHandle: @Composable () -> Unit = { BottomSheetDefaults.DragHandle() },
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalGlass.current
    val inside: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().pulledByFinger(), content = content) }
    if (glass == null) {
        ModalBottomSheet(onDismissRequest, sheetState = sheetState, containerColor = containerColor, contentColor = contentColor,
            dragHandle = dragHandle) { inside() }
        return
    }
    val backdrop = LocalGlassBackdrop.current
    ModalBottomSheet(onDismissRequest, sheetState = sheetState,
        containerColor = if (backdrop == null) glass.sheet.tint.copy(alpha = 1f) else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Szyba rysowana pod uchwytem na całą wysokość arkusza: to pierwszy element w środku, a kształt przycina sam arkusz.
        dragHandle = {
            Box(Modifier.glassSheet(glass, backdrop) { runCatching { sheetState.requireOffset() }.getOrDefault(0f) }) {
                GlassPane(glass, dragHandle)
            }
        }) { GlassPane(glass, inside) }
}

/** Komunikat na dole ekranu; w motywie "Szkło" kapsułka nad pływającym paskiem. */
@Composable
fun ElektronSnackbarHost(state: SnackbarHostState) {
    val glass = LocalGlass.current
    if (glass == null) { SnackbarHost(state); return }
    val backdrop = LocalOverScreen.current?.backdrop
    SnackbarHost(state, Modifier.padding(bottom = LocalDockInset.current)) { data ->
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 480.dp).glassShadow(glass, GLASS_MENU)
            .glass(glass, backdrop, GLASS_MENU, glass.window, GlassOptics.PANEL).padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Treść na szybie okna: karty i pola są jaśniejszym szkłem zamiast kolorów ekranu, a okna otwierane z tego okna
 * mają pełne tło (rozmyty ekran pod nimi byłby nie tym, co widać obok).
 */
@Composable
internal fun GlassPane(glass: Glass, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val onPane = remember(colors, glass) { GlassTheme.onWindow(colors, glass) }
    val style = LocalTextStyle.current
    MaterialTheme(colorScheme = onPane, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
        // MaterialTheme ustawia zwykły styl tekstu - tytuły okien zmalałyby do niego.
        CompositionLocalProvider(LocalTextStyle provides style, LocalGlassBackdrop provides null, LocalOverScreen provides null,
            content = content)
    }
}

/** Lżejsze przyciemnienie ekranu za szklanym oknem - przez szkło ma być widać treść, a nie czerń. */
@Composable
private fun SofterDim(glass: Glass) {
    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(if (glass.dark) 0.45f else 0.25f) }
}

private val GLASS_MENU = RoundedCornerShape(22.dp)
