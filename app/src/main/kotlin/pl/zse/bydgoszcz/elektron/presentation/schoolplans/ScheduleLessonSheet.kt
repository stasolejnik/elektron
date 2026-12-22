package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleSubstitutions
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.presentation.common.LessonField
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNotice
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNoticeNote
import pl.zse.bydgoszcz.elektron.presentation.common.LessonPanel
import pl.zse.bydgoszcz.elektron.presentation.common.LessonSheet
import java.time.LocalDate

/** [owner] to sala albo nauczyciel, którego plan jest otwarty. Każda grupa ma osobny zestaw pól. */
@Composable
internal fun ScheduleLessonSheet(
    schedule: SchoolSchedule, date: LocalDate, number: Int, owner: String,
    teacherName: (String) -> String?,
    substitutions: (LocalDate) -> Flow<List<Substitution>>,
    onOpen: (String) -> Unit, onDismiss: () -> Unit
) {
    val lessons = remember(schedule, date, number) { schedule.day(date.dayOfWeek.value).filter { it.number == number } }
    val subs by remember(date) { substitutions(date) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val title = lessons.mapNotNull { it.subject }.distinct().joinToString(" / ").ifEmpty { "Lekcja" }

    LessonSheet(title, date, number, schedule.bells[number], onDismiss) {
        if (lessons.isEmpty()) Text("Tej lekcji nie ma już w planie.")
        lessons.forEach { lesson ->
            if (lessons.size > 1) {
                val label = listOfNotNull(lesson.subject, lesson.classes.firstOrNull()).joinToString(" · ")
                if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 4.dp).semantics { heading() })
            }
            val changes = ScheduleSubstitutions.forLesson(lesson, subs)
            changes.forEach { sub ->
                LessonNotice(Icons.Outlined.SwapHoriz,
                    if (SubstitutionDisplay.freesLesson(sub)) "Lekcja się nie odbywa" else "Zastępstwo") {
                    Text(listOfNotNull(classOf(sub).takeIf { lesson.classes.size > 1 }, SubstitutionDisplay.headline(sub))
                        .joinToString(" · "), style = MaterialTheme.typography.titleLarge)
                    SubstitutionDisplay.place(sub)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    LessonNoticeNote(SubstitutionDisplay.notes(sub))
                }
            }
            LessonPanel {
                if (changes.isNotEmpty()) Text("Pierwotny plan", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp).semantics { heading() })
                if (lesson.classes.isNotEmpty()) LessonField(Icons.Outlined.Group,
                    if (lesson.classes.size > 1) "Oddziały" else "Oddział", lesson.classes.joinToString(", "))
                if (schedule.kind == SchoolSchedule.Kind.ROOM) LessonField(Icons.Outlined.MeetingRoom, "Sala", owner)
                else lesson.room?.let { room ->
                    LessonField(Icons.Outlined.MeetingRoom, "Sala", roomShort(room), "Pokaż plan sali",
                        lesson.roomId?.let { id -> { onOpen(id) } })
                }
                if (schedule.kind == SchoolSchedule.Kind.TEACHER) LessonField(Icons.Outlined.Person, "Nauczyciel", owner)
                else lesson.teacher?.let { code ->
                    val name = lesson.teacherId?.let(teacherName)?.let { "$it ($code)" } ?: code
                    LessonField(Icons.Outlined.Person, "Nauczyciel", name, "Pokaż plan nauczyciela",
                        lesson.teacherId?.let { id -> { onOpen(id) } })
                }
            }
        }
        hint("Plan i zastępstwa ze stron szkoły, zapisane w aplikacji.")?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}
