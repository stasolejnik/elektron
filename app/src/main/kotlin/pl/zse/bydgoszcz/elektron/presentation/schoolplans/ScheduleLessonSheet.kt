package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleSubstitutions
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import kotlinx.coroutines.flow.Flow
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState

/**
 * Szczegóły lekcji z planu nauczyciela / sali (jak w zakładce Plan): dzień, numer i godziny, oddziały, sala i nauczyciel.
 * Sala albo nauczyciel z własnym planem prowadzą do niego. Kilka grup w tym samym czasie - każda osobno.
 * [owner] - nauczyciel albo sala, której plan jest otwarty (w jej planie lekcja nie ma tego pola).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleLessonSheet(
    schedule: SchoolSchedule, date: LocalDate, number: Int, owner: String,
    teacherName: (String) -> String?,
    substitutions: (LocalDate) -> Flow<List<Substitution>>,
    onOpen: (String) -> Unit, onDismiss: () -> Unit
) {
    val lessons = remember(schedule, date, number) { schedule.day(date.dayOfWeek.value).filter { it.number == number } }
    val subs by remember(date) { substitutions(date) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val bell = schedule.bells[number]
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding()) {
            Text(lessons.mapNotNull { it.subject }.distinct().joinToString(" / ").ifEmpty { "Lekcja" },
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            DetailField("Dzień", date.dayOfWeek.getDisplayName(TextStyle.FULL, PL) + ", " + date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
            DetailField("Lekcja", "$number. lekcja" + (bell?.let { " · ${bellText(it)}" } ?: ""))
            if (lessons.isEmpty()) DetailField("Plan", "Tej lekcji nie ma już w planie.")
            lessons.forEachIndexed { i, lesson ->
                if (lessons.size > 1) {
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(listOfNotNull(lesson.subject, lesson.classes.firstOrNull()).joinToString(" · "), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                }
                if (lesson.classes.isNotEmpty()) DetailField(if (lesson.classes.size > 1) "Oddziały" else "Oddział", lesson.classes.joinToString(", "))
                if (schedule.kind == SchoolSchedule.Kind.ROOM) DetailField("Sala", owner)
                else lesson.room?.let { room ->
                    DetailField("Sala", roomShort(room), link = lesson.roomId?.let { id -> { onOpen(id) } }, linkLabel = "Pokaż plan sali")
                }
                if (schedule.kind == SchoolSchedule.Kind.TEACHER) DetailField("Nauczyciel", owner)
                else lesson.teacher?.let { code ->
                    val name = lesson.teacherId?.let(teacherName)?.let { "$it ($code)" } ?: code
                    DetailField("Nauczyciel", name, link = lesson.teacherId?.let { id -> { onOpen(id) } }, linkLabel = "Pokaż plan nauczyciela")
                }
                ScheduleSubstitutions.forLesson(lesson, subs).forEach { sub ->
                    DetailField(if (SubstitutionDisplay.freesLesson(sub)) "Zmiana - lekcja się nie odbywa" else "Zastępstwo",
                        listOfNotNull(classOf(sub).takeIf { lesson.classes.size > 1 }, SubstitutionDisplay.headline(sub), SubstitutionDisplay.place(sub),
                            SubstitutionDisplay.notes(sub)).joinToString(" · "), valueColor = MaterialTheme.colorScheme.tertiary)
                }
            }
            Text("Plan ze strony szkoły, zastępstwa ze strony zastępstw (zapisane w aplikacji).", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Pole szczegółów jak w zakładce Plan; z [link] - cały wiersz prowadzi do planu (strzałka po prawej). */
@Composable
private fun DetailField(label: String, value: String, link: (() -> Unit)? = null, linkLabel: String? = null,
    valueColor: Color = Color.Unspecified) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (link == null) 12.dp else 4.dp)
            .then(if (link != null) Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = linkLabel, onClick = link).padding(vertical = 4.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = when {
                link != null -> colors.primary
                valueColor != Color.Unspecified -> valueColor
                else -> colors.onSurface
            })
        }
        if (link != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}
