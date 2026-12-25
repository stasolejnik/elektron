package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder

private val polish = Locale.forLanguageTag("pl-PL")
private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", polish)

/** Taki sam numer w widoku dnia i w szczegółach. Kolor użytkownika może być bardzo jasny. */
@Composable
internal fun LessonNumber(
    number: Int, large: Boolean = false, current: Boolean = false,
    substitution: Boolean = false, subjectColor: Color? = null
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        substitution -> colors.onTertiaryContainer.copy(alpha = 0.09f)
        subjectColor != null -> subjectColor
        current -> colors.primary
        else -> colors.primaryContainer
    }
    val foreground = when {
        substitution -> colors.onTertiaryContainer
        subjectColor != null -> if (subjectColor.luminance() > 0.179f) Color.Black else Color.White
        current -> colors.onPrimary
        else -> colors.onPrimaryContainer
    }
    val size = if (large) 56.dp else 34.dp
    Box(
        Modifier.defaultMinSize(size, size)
            .background(background, if (large) MaterialTheme.shapes.medium else MaterialTheme.shapes.small)
            .padding(horizontal = 4.dp)
            .clearAndSetSemantics { contentDescription = "$number. lekcja" },
        contentAlignment = Alignment.Center
    ) {
        Text(number.toString(), color = foreground, fontWeight = FontWeight.Bold,
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
    }
}

/** Wspólny nagłówek planu ucznia, sali i nauczyciela. Treść przewija się razem z nagłówkiem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonSheet(
    title: String, date: LocalDate, number: Int, bell: Pair<LocalTime, LocalTime>?,
    onDismiss: () -> Unit, subjectColor: Color? = null, content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    ElektronSheet(
        onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState(),
        containerColor = colors.surface, contentColor = colors.onSurface,
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 2.dp).size(36.dp, 4.dp)
                .background(colors.outline, MaterialTheme.shapes.extraSmall)
                .semantics { contentDescription = "Uchwyt do przeciągania" })
        }
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(date.format(dateFormat).replaceFirstChar { it.titlecase(polish) },
                    style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Zamknij szczegóły", tint = colors.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                LessonNumber(number, large = true, subjectColor = subjectColor)
                Column(Modifier.weight(1f)) {
                    Text(title, style = type.headlineSmall, modifier = Modifier.semantics { heading() })
                    bell?.let { (from, to) ->
                        val minutes = Duration.between(from, to).toMinutes()
                        val range = DateTexts.hours(from, to)
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Text(if (minutes > 0) "$range  ($minutes\u00A0min)" else range,
                                style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
internal fun LessonPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

/** Strzałkę i akcję dostają wyłącznie pola z dostępnym planem. */
@Composable
internal fun LessonField(
    icon: ImageVector, label: String, value: String, linkLabel: String? = null, link: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val navigation = if (link == null) Modifier else Modifier.clickable(
        onClickLabel = linkLabel, role = Role.Button, onClick = link)
    Row(
        Modifier.fillMaxWidth().then(navigation).semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, tint = if (link == null) colors.onSurfaceVariant else colors.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        if (link != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
}

/** Uwagi szkoły w karcie zastępstwa: pod linią i z ikoną informacji, jak na kartach w Zastępstwach ([SubstitutionNote]). */
@Composable
internal fun LessonNoticeNote(note: String?) {
    if (note.isNullOrBlank()) return
    val color = LocalContentColor.current
    HorizontalDivider(Modifier.padding(top = 6.dp), color = color.copy(alpha = 0.2f))
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Info, "Uwagi szkoły", Modifier.padding(top = 1.dp).size(18.dp))
        Text(note, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun LessonNotice(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, border = glassBorder()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                content()
            }
        }
    }
}
