package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassIcons
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassGap
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder

/**
 * Kliknięcie w stylu iOS: element lekko się zmniejsza i przygasa przy dotyku
 * (sprężyna), bez materiałowego "ripple".
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(enabled: Boolean = true, onClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onLongClickLabel: String? = null, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    val alpha by animateFloatAsState(if (pressed) 0.85f else 1f, label = "pressAlpha")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
        .then(if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier)
        .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled,
            onClickLabel = onClickLabel, role = Role.Button, onClick = onClick,
            onLongClick = onLongClick, onLongClickLabel = onLongClickLabel)
}

/** Karta z domyślnym tłem powierzchni (biała / #1C1C1E), bez cienia. */
@Composable
fun ElektronCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    onClick: (() -> Unit)? = null,
    /** Opis akcji dla czytnika ekranu (TalkBack: "dwukrotnie dotknij, aby ..."). */
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(onClickLabel = onClickLabel, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClickLabel) else Modifier),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = glassBorder(),
        content = content
    )
}

/** Nagłówek sekcji na ekranach list (ikona w kolorze akcentu + pogrubiony tytuł). */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        // Odstęp od karty pod spodem daje lista (spacedBy) - dawniej dodatkowe 8 dp robiło przerwę
        // między nagłówkiem a jego kartą większą niż między kartami.
        modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/** Tytuł strony kategorii Ustawień - sekcja o tym tytule nie powtarza go w nagłówku. */
val LocalSectionPageTitle = staticCompositionLocalOf<String?> { null }

/**
 * Grupowana sekcja w stylu Ustawień iOS: nagłówek (z ikoną w kolorze akcentu) NAD kartą,
 * zawartość w karcie, opcjonalna stopka pod kartą.
 */
@Composable
fun GroupedSection(
    title: String?,
    footer: String? = null,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        // Na stronie kategorii Ustawień o tym samym tytule nagłówek sekcji byłby powtórzeniem.
        if (title != null && title != LocalSectionPageTitle.current) {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ElektronCard {
            Column(Modifier.padding(vertical = 2.dp), content = content)
        }
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
        }
    }
}

/**
 * Duży tytuł ekranu - stały, w jednym miejscu (bez zwijania do małego paska: przewijanie najpierw
 * zwijało pasek, a dopiero potem ruszało treść, przez co trudno się przewijało). Ekrany podają
 * TopAppBarDefaults.pinnedScrollBehavior() - nie zabiera przewijania treści.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LargeTitleBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    navigationIcon: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    ElektronTopBar(
        title = {
            val font = MaterialTheme.typography.headlineMedium
            Text(title, style = font, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = rememberTitleSize(font), modifier = Modifier.semantics { heading() })
        },
        navigationIcon = { navigationIcon?.let { icon -> GlassIcons(Modifier.padding(start = glassGap(10.dp))) { icon() } } },
        actions = { GlassIcons(Modifier.padding(end = glassGap(10.dp)), content = actions) },
        expandedHeight = 64.dp,
        scrollBehavior = scrollBehavior
    )
}

/** Tytuł ekranu przy największych literach maleje, zamiast się urywać ("Nazwy i kol…"). Tekst musi mieć [TextOverflow.Ellipsis]. */
@Composable
internal fun rememberTitleSize(font: TextStyle): TextAutoSize = remember(font) { TitleSize(font.fontSize.value) }

/**
 * Największy napis, który się nie urywa, od pełnej wielkości w dół. Gotowe [TextAutoSize.StepBased] liczy kroki od
 * najmniejszej, więc przy dużych literach zmniejszało też tytuły, które się mieszczą.
 */
private data class TitleSize(private val full: Float) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        // Najmniej tyle, ile zwykły drobny tekst bez powiększenia liter.
        val smallest = 12.dp.toSp().value.coerceAtMost(12f)
        return (generateSequence(full) { it - 1f }.takeWhile { it > smallest }.map { it.sp }.firstOrNull { size ->
            val layout = performLayout(constraints, text, size)
            layout.lineCount == 0 || !layout.isLineEllipsized(layout.lineCount - 1)
        } ?: smallest.sp)
    }
}

/**
 * Wiersz listy ma mało miejsca na tekst: wąski telefon albo duże litery (360 dp przy 130% to tyle, co 277 dp). Dopiski
 * z prawej strony - godziny lekcji, "do 5. lekcji", "za 13 min" - schodzą wtedy pod nazwę, zamiast ją łamać i ucinać.
 */
@Composable
internal fun narrowRows(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() / fontScale < 330.dp }

/** Największa szerokość treści ekranu na tablecie i w poziomie - dłuższe linie i karty są nieczytelne. */
val MAX_CONTENT_WIDTH = 840.dp
