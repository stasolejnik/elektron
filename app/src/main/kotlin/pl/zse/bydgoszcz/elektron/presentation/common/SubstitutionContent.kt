package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.LineBreak
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.shape.CircleShape
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

private val shortDate = DateTimeFormatter.ofPattern("dd.MM")

/** Wspólna treść karty na stronie głównej i w Zastępstwach. Dopisek ma całą szerokość karty. */
@Composable
internal fun SubstitutionContent(
    entry: Substitution, showDate: Boolean = false, mark: SubstitutionChanges.Mark? = null
) {
    val personal = LocalPersonalization.current
    val s = personal.teachers.substitution(entry)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = colors.tertiaryContainer) {
            Column(Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.lessonNumber.toString(), style = type.titleLarge, fontWeight = FontWeight.Bold)
                if (showDate) Text(s.date.format(shortDate), style = type.labelSmall)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(SubstitutionDisplay.headline(s), style = type.titleMedium.copy(lineBreak = LineBreak.Heading))
                if (mark != null) {
                    Surface(shape = if (LocalGlass.current == null) RoundedCornerShape(7.dp) else CircleShape, color = colors.primaryContainer) {
                        Text(mark.label, style = type.labelSmall, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                    }
                }
            }
            SubstitutionDisplay.place(s)?.let { Text(it, style = type.bodyMedium) }
            val original = listOfNotNull(personal.subjectName(s.originalSubject),
                TeacherNames.display(s.originalTeacher).ifBlank { null },
                s.groupNumber?.let { "grupa $it" }).joinToString(" · ")
            if (original.isNotEmpty()) Text("Za: $original", style = type.bodySmall, color = colors.onSurfaceVariant)
            if (s.fromNotes) Text(SubstitutionDisplay.FROM_NOTES_LABEL, style = type.bodySmall, color = colors.onSurfaceVariant)
        }
    }
    SubstitutionNote(s)
}

@Composable
internal fun SubstitutionNote(
    sub: Substitution, foreground: Color = MaterialTheme.colorScheme.onSurface,
    accent: Color = MaterialTheme.colorScheme.tertiary
) {
    val note = remember(sub) { SubstitutionDisplay.noteForScreen(sub) } ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        HorizontalDivider(color = foreground.copy(alpha = 0.14f))
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Info, "Uwagi szkoły", tint = accent, modifier = Modifier.padding(top = 1.dp).size(18.dp))
            Text(note, style = MaterialTheme.typography.bodyMedium, color = foreground)
        }
    }
}
