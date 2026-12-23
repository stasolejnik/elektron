package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassPill
import pl.zse.bydgoszcz.elektron.presentation.common.glass.drawEdge
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassControl
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Contrast
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Glass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

// Przyciski, przełączniki i chipy aplikacji. W zwykłym wyglądzie to elementy Material bez zmian, w motywie "Szkło" -
// szklane kapsułki. Ekrany używają tylko ich, więc cały wygląd zmienia się w jednym miejscu.

/** Główny przycisk w kolorze akcentu. */
@Composable
fun ElektronButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonDefaults.shape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit
) {
    val glass = LocalGlass.current
    Button(onClick, modifier, enabled, shape = if (glass == null) shape else CircleShape, colors = accentButton(glass),
        border = glass?.accentBorder?.takeIf { enabled }, contentPadding = contentPadding, content = content)
}

@Composable
private fun accentButton(glass: Glass?): ButtonColors =
    if (glass == null) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(glass.accent, glass.onAccent)

/** Przycisk drugoplanowy w odcieniu akcentu. */
@Composable
fun ElektronTonalButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonDefaults.filledTonalShape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit
) {
    val glass = LocalGlass.current
    FilledTonalButton(onClick, modifier, enabled, shape = if (glass == null) shape else CircleShape,
        border = glass?.cardBorder, contentPadding = contentPadding, content = content)
}

/** Przycisk z obrysem; w motywie "Szkło" szara kapsułka. */
@Composable
fun ElektronOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val glass = LocalGlass.current
    if (glass == null) OutlinedButton(onClick, modifier, enabled, content = content)
    else OutlinedButton(onClick, modifier, enabled, shape = CircleShape, border = glass.cardBorder, content = content,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = glass.fill, contentColor = MaterialTheme.colorScheme.onSurface))
}

/** Rola przycisku w szklanym oknie ([ElektronDialog]): główna czynność w kolorze akcentu, pozostałe szare. */
internal enum class DialogSlot { MAIN, OTHER }

/** null - poza oknem z pytaniem: przycisk tekstowy zostaje samym tekstem. */
internal val LocalDialogSlot = compositionLocalOf<DialogSlot?> { null }

/** Przycisk tekstowy. [destructive] - czerwony, tylko dla usuwania i odrzucania. */
@Composable
fun ElektronTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val slot = LocalDialogSlot.current
    if (glass == null || slot == null) {
        TextButton(onClick, modifier, enabled, content = content,
            colors = if (destructive) ButtonDefaults.textButtonColors(contentColor = scheme.error) else ButtonDefaults.textButtonColors())
        return
    }
    val main = slot == DialogSlot.MAIN
    Button(onClick, modifier.heightIn(min = 48.dp), enabled, shape = CircleShape, elevation = null,
        border = when { !enabled -> null; main && !destructive -> glass.accentBorder; else -> glass.cardBorder },
        colors = when {
            destructive -> ButtonDefaults.buttonColors(scheme.errorContainer, scheme.onErrorContainer)
            main -> accentButton(glass)
            else -> ButtonDefaults.buttonColors(glass.fill, scheme.onSurface)
        }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        ProvideTextStyle(MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)) { content() }
    }
}

/** Chip wyboru (dzień, lekcja, grupa, filtr). */
@Composable
fun ElektronChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null, colors: SelectableChipColors = FilterChipDefaults.filterChipColors()
) {
    val glass = LocalGlass.current
    if (glass == null) {
        FilterChip(selected, onClick, label, modifier, leadingIcon = leadingIcon, colors = colors)
        return
    }
    val scheme = MaterialTheme.colorScheme
    FilterChip(selected, onClick, label, modifier, leadingIcon = leadingIcon, shape = CircleShape, elevation = null,
        border = if (selected) glass.accentBorder else glass.cardBorder,
        colors = FilterChipDefaults.filterChipColors(containerColor = glass.fill, labelColor = scheme.onSurface,
            selectedContainerColor = glass.accent, selectedLabelColor = glass.onAccent, selectedLeadingIconColor = glass.onAccent))
}

/** Jedna z kilku opcji obok siebie. W motywie "Szkło" kapsułka w kolorze akcentu przepływa między nimi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronSegments(
    labels: List<String>, index: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    icons: List<ImageVector>? = null
) {
    val glass = LocalGlass.current
    if (glass != null) {
        GlassSegments(glass, labels, index, onSelect, modifier, Role.RadioButton, enabled, icons)
        return
    }
    val font = MaterialTheme.typography.labelLarge
    val textSize = rememberSameTextSize(labels, font)
    SingleChoiceSegmentedButtonRow(modifier) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(selected = i == index, onClick = { onSelect(i) }, enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                icon = { icons?.let { Icon(it[i], null, Modifier.size(SegmentedButtonDefaults.IconSize)) } }) {
                if (icons != null) Text(label)
                else Box(contentAlignment = Alignment.Center) {
                    // Przy dużych literach nazwa maleje zamiast dzielić się na dwie linie ("Ciem-ny"). Wysokość wiersza idzie za
                    // wielkością liter: stała (20 sp) nie mieściłaby się przy mniejszych i dobór kończyłby zawsze na najmniejszych.
                    Text(label, maxLines = 1, autoSize = textSize,
                        style = LocalTextStyle.current.copy(lineHeight = (font.lineHeight.value / font.fontSize.value).em))
                }
            }
        }
    }
}

/**
 * Wielkość liter wspólna dla napisów obok siebie: przy dużych literach maleją razem, a nie każdy osobno. Wyznacza ją ten,
 * który mieści się najgorzej.
 */
@Composable
internal fun rememberSameTextSize(labels: List<String>, style: TextStyle): TextAutoSize {
    val measurer = rememberTextMeasurer()
    return remember(labels, style, measurer) { SameTextSize(labels, style, measurer) }
}

private class SameTextSize(private val labels: List<String>, private val style: TextStyle, private val measurer: TextMeasurer) : TextAutoSize {
    private var space = -1
    private var common = style.fontSize

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        // Części przełącznika bywają o piksel różnej szerokości, więc wielkość liczona z takim zapasem pasuje do każdej.
        if (abs(constraints.maxWidth - space) > 1) {
            space = constraints.maxWidth
            common = generateSequence(style.fontSize.value) { it - 0.5f }.takeWhile { it > SMALLEST_LABEL }.map { it.sp }
                .firstOrNull { size -> labels.all { width(it, size) < space } } ?: SMALLEST_LABEL.sp
        }
        return common
    }

    private fun width(label: String, size: TextUnit): Int =
        measurer.measure(label, style.copy(fontSize = size), maxLines = 1, softWrap = false).size.width

    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)

    private companion object {
        /** Tak mały napis tylko na bardzo wąskim ekranie z największymi literami - inaczej byłby ucięty. */
        const val SMALLEST_LABEL = 7f
    }
}

/** Szklany przełącznik kilku opcji: tor z krawędzią i kapsułka zaznaczenia na sprężynie. */
@Composable
internal fun GlassSegments(
    glass: Glass, labels: List<String>, index: Int, onSelect: (Int) -> Unit, modifier: Modifier, role: Role,
    enabled: Boolean = true, icons: List<ImageVector>? = null
) {
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val font = MaterialTheme.typography.labelLarge
    val textSize = rememberSameTextSize(labels, font)
    Box(modifier.selectableGroup().glassControl(glass, CircleShape, flat = glass.fill).graphicsLayer { alpha = if (enabled) 1f else 0.5f }) {
        GlassPill(glass, labels.size, wider = (-8).dp, color = glass.accent, inset = 4.dp, strength = 0.7f) {
            val center = (index + 0.5f) / labels.size
            if (rtl) 1f - center else center
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { option, title ->
                val selected = option == index
                val color by animateColorAsState(if (selected) glass.onAccent else scheme.onSurface, tween(180), label = "segment")
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                    .selectable(selected, enabled = enabled, role = role) { onSelect(option) }.padding(horizontal = 9.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    icons?.let { Icon(it[option], null, Modifier.size(18.dp), tint = color) }
                    Text(title, style = font, maxLines = 1, autoSize = textSize, color = color)
                }
            }
        }
    }
}

/** Przełącznik. W motywie "Szkło" szeroka kapsułka przepływa na sprężynie i lekko się przy tym rozciąga. */
@Composable
fun ElektronSwitch(
    checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors()
) {
    val glass = LocalGlass.current
    if (glass == null) {
        Switch(checked, onCheckedChange, modifier, enabled = enabled, colors = colors)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val at = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) { at.animateTo(if (checked) 1f else 0f, spring(dampingRatio = 0.74f, stiffness = 520f)) }
    // Na bardzo jasnym akcencie (np. kolory z tapety w ciemnym motywie) biały uchwyt byłby niewidoczny.
    val thumb = if (Contrast.of(Color.White, glass.accent) >= 1.8f) Color.White else glass.onAccent
    val touch = if (onCheckedChange == null) Modifier
        else Modifier.minimumInteractiveComponentSize().clip(CircleShape).toggleable(checked, enabled, Role.Switch, onValueChange = onCheckedChange)
    Canvas(modifier.then(touch).size(54.dp, 30.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }) {
        val on = at.value.coerceIn(0f, 1f)
        val track = Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2)))
        drawOutline(track, lerp(scheme.outline, glass.accent, on))
        drawEdge(track, glass, 0.5f)
        val inset = 3.dp.toPx()
        val height = size.height - inset * 2
        val width = (31.dp.toPx() * (1f + (abs(at.velocity) * 0.05f).coerceAtMost(0.25f)))
        val x = (size.width - inset * 2 - width) * if (rtl) 1f - at.value else at.value
        val left = (inset + x).coerceIn(inset, size.width - inset - width)
        val corner = CornerRadius(height / 2)
        drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(left, inset + 1.dp.toPx()), Size(width, height), corner)
        drawRoundRect(lerp(Color.White, thumb, on), Offset(left, inset), Size(width, height), corner)
    }
}

/** Kółko wyboru na liście (dotyk obsługuje cały wiersz). W motywie "Szkło" zaznaczone kółko ma ptaszek. */
@Composable
fun ElektronRadio(selected: Boolean, enabled: Boolean = true) {
    val glass = LocalGlass.current
    if (glass == null) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val on by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "radio")
    Box(Modifier.size(24.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val circle = Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2)))
            drawOutline(circle, scheme.onSurfaceVariant, alpha = (1f - on).coerceIn(0f, 1f), style = Stroke(1.5.dp.toPx()))
            if (on > 0f) {
                drawCircle(glass.accent, radius = size.minDimension / 2 * on.coerceAtMost(1.05f))
                drawEdge(circle, glass, 0.6f * on.coerceIn(0f, 1f))
            }
        }
        if (on > 0.05f) Icon(Icons.Filled.Check, null, tint = glass.onAccent,
            modifier = Modifier.size(16.dp).graphicsLayer { scaleX = on; scaleY = on; alpha = on.coerceIn(0f, 1f) })
    }
}

/** Suwak. W motywie "Szkło" cienki tor i szeroka, biała kapsułka, która rośnie pod palcem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronSlider(
    state: SliderState, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true
) {
    val glass = LocalGlass.current
    if (glass == null) {
        Slider(state = state, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished, modifier = modifier, enabled = enabled)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val scale by animateFloatAsState(if (pressed || dragged) 1.14f else 1f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "sliderThumb")
    Slider(state = state, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished,
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.45f }, enabled = enabled, interactionSource = interaction,
        thumb = {
            Canvas(Modifier.size(38.dp, 24.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .dropShadow(CircleShape, Shadow(radius = 6.dp, color = Color.Black.copy(alpha = 0.24f), offset = DpOffset(0.dp, 2.dp)))) {
                val corner = CornerRadius(size.height / 2)
                drawRoundRect(Color.White, cornerRadius = corner)
                // Biały uchwyt na białej karcie odcina cienka linia.
                if (!glass.dark) drawRoundRect(Color.Black.copy(alpha = 0.10f), cornerRadius = corner, style = Stroke(0.8.dp.toPx()))
            }
        },
        track = { slider ->
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                val corner = CornerRadius(size.height / 2)
                drawRoundRect(scheme.outline.copy(alpha = 0.55f), cornerRadius = corner)
                val width = size.width * slider.coercedValueAsFraction
                drawRoundRect(glass.accent, Offset(if (rtl) size.width - width else 0f, 0f), Size(width, size.height), corner)
            }
        })
}

/** Kształt pola tekstowego z obrysem: w motywie "Szkło" okrągły jak pozostałe elementy. */
@Composable
fun fieldShape(): Shape = if (LocalGlass.current == null) OutlinedTextFieldDefaults.shape else RoundedCornerShape(18.dp)
