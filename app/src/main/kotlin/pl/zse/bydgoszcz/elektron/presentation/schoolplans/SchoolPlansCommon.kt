package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.PlanTabs
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassControl
import pl.zse.bydgoszcz.elektron.presentation.common.narrowRows
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder

// Wspólne elementy okna "Plany szkoły": formaty, nazwy sal, karta listy, zakładki, komunikaty.

internal val PL: Locale = Locale.forLanguageTag("pl-PL")

internal val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val combiningMarks = Regex("\\p{M}+")

/** Tekst do wyszukiwania: małe litery bez polskich znaków ("Ślęzak" znajduje się po "slezak"). */
internal fun searchable(text: String): String =
    Normalizer.normalize(text.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(combiningMarks, "")

/** Przecinek bez odstępu ("przedsiębiorczość,geografia") skleja dwa słowa w jedno - w wąskim wierszu dzieliło się w środku. */
private val TIGHT_COMMA = Regex(",(?=\\p{L})")

/** Opis sali z wielkiej litery ("niemiecki" -> "Niemiecki"); bez opisu - "Sala". */
internal fun roomDescription(description: String?): String =
    description?.replace('_', ' ')?.replace(TIGHT_COMMA, ", ")?.replaceFirstChar { it.uppercase() } ?: "Sala"

/**
 * Pozycja list (nauczyciel, sala, wolna sala) w stylu lekcji z zakładki Plan: karta, po lewej skrót nauczyciela
 * albo numer sali w kolorze akcentu, obok nazwa i opis, po prawej dodatkowa informacja i strzałka.
 */
@Composable
internal fun PlanItemCard(
    lead: String, title: String, subtitle: String? = null, trailing: String? = null,
    onClickLabel: String, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val narrow = narrowRows()
    // Kolumna numeru rośnie z czcionką: trzycyfrowe sale przy 200% nie rozpychają wiersza i nazwy są w jednej linii pionowej.
    val leadWidth = maxOf(44.dp, with(LocalDensity.current) { MaterialTheme.typography.titleMedium.fontSize.toDp() } * 2f)
    Card(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = onClickLabel, onClick = onClick).semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHighest),
        border = glassBorder()
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.defaultMinSize(minWidth = leadWidth, minHeight = 38.dp)
                .background(colors.primaryContainer, MaterialTheme.shapes.small).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center) {
                Text(lead, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer, textAlign = TextAlign.Center)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val lines = listOfNotNull(subtitle, trailing?.takeIf { narrow })
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            if (!narrow) trailing?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/** Zakładki na całą szerokość; przy małej szerokości lub dużej czcionce przewijane, żeby nazwy się nie ucinały. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SchoolPlanTabs(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("Nauczyciele", "Sale", "Wolne sale")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Trzy zakładki obok siebie, dopóki napisy maleją przy tym najwyżej odrobinę; dalej w pełnej wielkości, z przewijaniem.
        if (maxWidth.value / LocalDensity.current.fontScale < 250f) {
            val colors = MaterialTheme.colorScheme
            val glass = LocalGlass.current
            val shape = if (glass == null) MaterialTheme.shapes.large else CircleShape
            val pill = if (glass == null) MaterialTheme.shapes.medium else CircleShape
            PrimaryScrollableTabRow(
                selectedTabIndex = selected, edgePadding = 0.dp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    .then(if (glass == null) Modifier else Modifier.glassControl(glass, shape, flat = glass.fill)).clip(shape),
                containerColor = if (glass == null) colors.surfaceContainerHighest else Color.Transparent, indicator = {}, divider = {}
            ) {
                labels.forEachIndexed { index, title ->
                    val active = selected == index
                    Tab(
                        selected = active, onClick = { onSelect(index) },
                        selectedContentColor = glass?.onAccent ?: colors.onPrimary,
                        unselectedContentColor = if (glass == null) colors.onSurfaceVariant else colors.onSurface,
                        modifier = Modifier.padding(4.dp).clip(pill)
                            .then(if (active) Modifier.background(glass?.accent ?: colors.primary) else Modifier),
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }
        } else PlanTabs(labels, selected, onSelect, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

/** Nagłówek okna planów z zakładkami, od dołu paska stanu. */
@Composable
internal fun PlansTopBar(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), content = content)

/** "104" -> "Sala 104"; nazwy własne ("Hala2", "pc2") bez dopisku. */
internal fun roomTitle(label: String): String = if (label.firstOrNull()?.isDigit() == true) "Sala $label" else label

@Composable
internal fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
}

internal val DM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")

/** Inicjał imienia sklejony z nazwiskiem ("J.\u00A0Kowalska") - jak w zakładce Plan. */
internal val INITIAL_SPACE = Regex("^(\\p{Lu}\\.) ")

/** Oddział z grupą w zastępstwie ("3D gr. 2"), gdy lekcja ma kilka oddziałów albo zastępstwo jest dla grupy. */
internal fun classOf(sub: Substitution): String =
    sub.classShortName + (sub.groupNumber?.let { " gr. $it" } ?: "")

/** Sala w planie nauczyciela: numer jako "s. 110", nazwy własne ("Hala2") bez dopisku. */
internal fun roomShort(room: String): String = if (room.firstOrNull()?.isDigit() == true) Rooms.label(room) else room

/** "1 lekcja", "3 lekcje", "7 lekcji". */
internal fun lessonsCount(n: Int): String = "$n " + when {
    n == 1 -> "lekcja"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "lekcje"
    else -> "lekcji"
}

internal fun bellText(bell: Pair<LocalTime, LocalTime>) = "${bell.first}-${bell.second}"

internal fun fetched(millis: Long): String {
    val at = Instant.ofEpochMilli(millis).atZone(AppClock.schoolZone).toLocalDateTime()
    val today = AppClock.today()
    return when (at.toLocalDate()) {
        today -> "dziś, ${at.format(HM)}"
        today.minusDays(1) -> "wczoraj, ${at.format(HM)}"
        else -> at.format(DateTimeFormatter.ofPattern("d.MM, H:mm"))
    }
}
