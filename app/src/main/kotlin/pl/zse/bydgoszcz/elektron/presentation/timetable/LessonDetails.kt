package pl.zse.bydgoszcz.elektron.presentation.timetable

import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.presentation.common.LessonField
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNotice
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNoticeNote
import pl.zse.bydgoszcz.elektron.presentation.common.LessonPanel
import pl.zse.bydgoszcz.elektron.presentation.common.LessonSheet
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansViewModel
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton

/** Szczegóły z widoku dnia i tygodnia, również po otwarciu zastępstwa. */
@Composable
internal fun LessonDetailsSheet(
    lesson: Lesson, userNote: LessonNote? = null, onEditNote: (() -> Unit)? = null,
    onOpenSchedule: ((String) -> Unit)? = null, onToggleVisibility: () -> Unit, onDismiss: () -> Unit
) {
    val personal = LocalPersonalization.current
    val sub = lesson.substitution
    val originalTitle = lesson.groups.mapNotNull { personal.subjectName(it.subject) }.distinct().joinToString(" / ")
        .ifBlank { lesson.note ?: "Lekcja" }

    // Przy kilku grupach zmiana może dotyczyć tylko jednej z nich.
    val replacement = sub?.takeIf { lesson.groups.size == 1 }?.let(SubstitutionDisplay::lesson)
    val color = if (sub == null) personal.subjectColor(lesson.groups.firstOrNull()?.subject) else null
    LessonSheet(replacement ?: originalTitle, lesson.date, lesson.number, lesson.timeFrom to lesson.timeTo,
        onDismiss, subjectColor = color) {
        // Najpierw aktualna sala i zastępca. Odnośniki do planów dotyczą pierwotnych zajęć.
        if (sub != null) {
            SubstitutionNoticeCard(personal.teachers.substitution(sub), possible = false, subjectInHeader = replacement != null, lesson = lesson)
            SubstitutionDisplay.otherGroups(lesson).forEach { SubstitutionNoticeCard(personal.teachers.substitution(it), possible = false, lesson = lesson) }
        } else {
            lesson.possibleSubstitutions.forEach { SubstitutionNoticeCard(personal.teachers.substitution(it), possible = true) }
        }
        lesson.shortened?.let { change ->
            LessonNotice(Icons.Outlined.Schedule, ShortenedLessons.label(change)) {
                if (change.timesChanged) Text("Zwykle ${DateTexts.hours(change.regularFrom, change.regularTo)}",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        lesson.note?.takeIf { sub == null && lesson.groups.isNotEmpty() }?.let {
            LessonNotice(Icons.Outlined.Info, if (lesson.moved == null) "Uwaga szkoły" else "Zmiana terminu") { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }

        lesson.groups.forEachIndexed { index, group ->
            val teacher = personal.teachers.teacher(group)
            val groupLabel = lessonGroupField(
                LessonGroups.parse(group.subject)?.label?.let(LessonGroups::displayLabel),
                if (teacher == null) JointGroups.describe(group.classRef, lesson.className) else null
            )
            val schoolName = SubjectStyles.key(group.subject)?.takeIf { personal.subjectName(group.subject) != it }
            val groupTitle = when {
                lesson.groups.size > 1 -> personal.subjectName(group.subject) ?: "Grupa ${index + 1}"
                replacement != null -> originalTitle
                else -> null
            }
            if (group.room == null && teacher == null && groupLabel == null && schoolName == null && groupTitle == null)
                return@forEachIndexed
            val label = listOfNotNull("Pierwotny plan".takeIf { sub != null }, groupTitle).joinToString(" · ")
            LessonPanel {
                if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).semantics { heading() })
                group.room?.let {
                    LessonField(Icons.Outlined.MeetingRoom, "Sala", it, "Pokaż plan sali",
                        scheduleAction(group.roomUrl, onOpenSchedule))
                }
                teacher?.let {
                    LessonField(Icons.Outlined.Person, "Nauczyciel", it, "Pokaż plan nauczyciela",
                        scheduleAction(group.teacherUrl, onOpenSchedule))
                }
                groupLabel?.let { LessonField(Icons.Outlined.Group, "Grupa", it.removePrefix("Grupa ")) }
                schoolName?.let { LessonField(Icons.Outlined.School, "Na stronie szkoły", it) }
            }
        }

        if (userNote != null) {
            LessonPanel {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.StickyNote2, null, tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp))
                    Text("Twoja notatka", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(start = 12.dp))
                    if (onEditNote != null) IconButton(onClick = onEditNote) {
                        Icon(Icons.Outlined.Edit, "Edytuj notatkę", tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp))
                    }
                }
                Text(userNote.text, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                if (userNote.subject.isNotBlank() && (userNote.subject != LessonNote.subject(lesson) ||
                        (replacement != null && replacement != originalTitle))) {
                    LessonField(Icons.Outlined.Info, "Zapisana dla", LessonNote.subjectLabel(userNote.subject, personal.styles))
                }
            }
        } else if (onEditNote != null) {
            ElektronButton(onClick = onEditNote, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Outlined.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Dodaj notatkę")
            }
        }
        ElektronTextButton(onClick = onToggleVisibility, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(if (lesson.hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (lesson.hidden) "Przywróć lekcję" else "Ukryj lekcję")
        }
    }
}

private fun scheduleAction(url: String?, open: ((String) -> Unit)?): (() -> Unit)? {
    val id = SchoolPlansViewModel.idOf(url) ?: return null
    if (open == null) return null
    return { open(id) }
}

@Composable
private fun SubstitutionNoticeCard(sub: Substitution, possible: Boolean, subjectInHeader: Boolean = false, lesson: Lesson? = null) {
    val heading = when {
        possible -> "Możliwe zastępstwo"
        lesson != null && SubstitutionDisplay.freesLesson(sub) -> SubstitutionDisplay.cancellationLabel(lesson, sub)
        else -> listOfNotNull("Zastępstwo", lesson?.let { SubstitutionDisplay.onlyGroup(it, sub) }?.let { "grupa $it" }).joinToString(" · ")
    }
    LessonNotice(if (possible) Icons.AutoMirrored.Outlined.HelpOutline else Icons.Outlined.SwapHoriz, heading) {
        val headline = SubstitutionDisplay.headline(sub, infoFirst = true)
        if (!subjectInHeader && !heading.startsWith(headline)) Text(headline, style = MaterialTheme.typography.titleLarge)
        SubstitutionDisplay.place(sub, infoFirst = true)?.let {
            Text(it, style = if (subjectInHeader) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
        }
        TeacherNames.display(sub.originalTeacher).takeIf { it.isNotBlank() }?.let {
            Text("Za: $it", style = MaterialTheme.typography.bodyMedium)
        }
        if (sub.fromNotes) Text(SubstitutionDisplay.FROM_NOTES_LABEL, style = MaterialTheme.typography.bodySmall)
        LessonNoticeNote(SubstitutionDisplay.noteForScreen(sub))
        if (possible) {
            sub.originalSubject?.let { Text("Przedmiot na stronie zastępstw: $it", style = MaterialTheme.typography.bodyMedium) }
            Text("Szkoła nie podała klasy. Pasują numer lekcji i nauczyciel. Sprawdź wpis w Zastępstwach " +
                "w części „Bez przypisanej klasy” lub zapytaj w szkole.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Pole "Grupa" w szczegółach lekcji: "Grupa 2", "Grupa 2, łączona z 1H", "Łączona z 1H", "Grupa łączona".
 * [joint] - opis z [JointGroups.describe] ("łączona z 1H" albo "grupa łączona").
 */
internal fun lessonGroupField(group: String?, joint: String?): String? = when {
    joint == null -> group
    group == null -> joint.replaceFirstChar { it.uppercase() }
    else -> "$group, ${joint.removePrefix("grupa ")}"
}
