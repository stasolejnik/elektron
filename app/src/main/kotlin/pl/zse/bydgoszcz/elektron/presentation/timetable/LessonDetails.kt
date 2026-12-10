package pl.zse.bydgoszcz.elektron.presentation.timetable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.JointGroups
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansViewModel
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton

/**
 * Szczegóły lekcji po dotknięciu (widok tygodnia i dnia): tylko dane, które aplikacja ma ze
 * strony szkoły - dzień, godziny, przedmiot, grupa, sala, nauczyciel, zastępstwo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonDetailsSheet(
    lesson: Lesson, userNote: LessonNote? = null, onEditNote: (() -> Unit)? = null,
    /** Plan sali / nauczyciela ze strony szkoły (id "s65", "n12"); null - pola bez linków. */
    onOpenSchedule: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val personal = LocalPersonalization.current
    val pl = Locale.forLanguageTag("pl-PL")
    val sub = lesson.substitution
    val title = lesson.groups.mapNotNull { personal.subjectName(it.subject) }.distinct().joinToString(" / ")
        .ifBlank { lesson.note ?: "Lekcja" }
    val dayName = lesson.date.dayOfWeek.getDisplayName(TextStyle.FULL, pl)

    // Od razu cała treść (bez stanu "do połowy"): przy zastępstwie okno jest dłuższe i dawniej
    // trzeba było je ręcznie rozwijać. Gdy treść się nie mieści (mały ekran, duża czcionka,
    // poziomo), okno sięga do góry ekranu, a treść przewija się w środku.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding()
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            Field("Dzień", "$dayName, ${lesson.date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}")
            Field("Lekcja", "${lesson.number}. lekcja · ${lesson.timeFrom}–${lesson.timeTo}")
            lesson.shortened?.let { s ->
                Field("Zmiana w szkole", ShortenedLessons.label(s) +
                    (if (s.timesChanged) ". Zwykle ${s.regularFrom}–${s.regularTo}." else ""), MaterialTheme.colorScheme.tertiary)
            }

            lesson.groups.forEachIndexed { i, g ->
                if (lesson.groups.size > 1) {
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(personal.subjectName(g.subject) ?: "Grupa ${i + 1}",
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 8.dp))
                }
                val key = SubjectStyles.key(g.subject)
                // Własna nazwa przedmiotu - pokazujemy też nazwę ze strony szkoły.
                if (key != null && personal.subjectName(g.subject) != key) Field("Na stronie szkoły", key)
                // Zajęcia łączone nie mają na stronie nauczyciela - opis ("łączona z 1H") idzie do grupy,
                // nie pod etykietę "Nauczyciel".
                val teacher = g.teacherFullName ?: g.teacherCode
                lessonGroupField(LessonGroups.parse(g.subject)?.label?.let { LessonGroups.displayLabel(it) },
                    if (teacher == null) JointGroups.describe(g.classRef, lesson.className) else null)
                    ?.let { Field("Grupa", it) }
                val roomId = SchoolPlansViewModel.idOf(g.roomUrl)
                val teacherId = SchoolPlansViewModel.idOf(g.teacherUrl)
                g.room?.let { Field("Sala", it, link = onOpenSchedule?.takeIf { roomId != null }?.let { open -> { open(roomId!!) } }, linkLabel = "Pokaż plan sali") }
                teacher?.let { Field("Nauczyciel", it, link = onOpenSchedule?.takeIf { teacherId != null }?.let { open -> { open(teacherId!!) } }, linkLabel = "Pokaż plan nauczyciela") }
            }

            if (sub != null) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    if (SubstitutionDisplay.freesLesson(sub)) "Lekcja się nie odbywa" else "Zastępstwo",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Field("Zmiana", SubstitutionDisplay.headline(sub), MaterialTheme.colorScheme.tertiary)
                // Lekcja z uwag w nagłówku ("edukacja zdrowotna") - zastępca i sala osobno, nie "D. Musierowicz · s. 111" jako "Gdzie".
                if (SubstitutionDisplay.lesson(sub) != null) {
                    sub.substituteTeacher?.trim()?.let { Field("Zastępca", it) }
                    SubstitutionDisplay.where(sub)?.let { Field("Gdzie", it) }
                } else SubstitutionDisplay.place(sub)?.let { Field("Gdzie", it) }
                Field("Za nauczyciela", TeacherNames.display(sub.originalTeacher))
                SubstitutionDisplay.notes(sub)?.let { Field("Uwagi", it) }
                if (sub.fromNotes) Field("Klasa", SubstitutionDisplay.FROM_NOTES_LABEL)
            }
            if (sub == null) lesson.possibleSubstitutions.forEach { p ->
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Możliwe zastępstwo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(bottom = 4.dp))
                Text("Szkoła nie podała klasy, ale numer lekcji i nauczyciel pasują do tej lekcji. Sprawdź w zakładce " +
                    "Zastępstwa (część „Bez przypisanej klasy”) albo zapytaj w szkole.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp))
                Field("Zmiana", SubstitutionDisplay.headline(p), MaterialTheme.colorScheme.tertiary)
                SubstitutionDisplay.place(p)?.let { Field("Gdzie", it) }
                Field("Za nauczyciela", TeacherNames.display(p.originalTeacher))
                p.originalSubject?.let { Field("Przedmiot na stronie zastępstw", it) }
                SubstitutionDisplay.notes(p)?.let { Field("Uwagi", it) }
            }
            userNote?.let {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Field("Twoja notatka", it.text)
                if (it.subject != LessonNote.subject(lesson))
                    Field("Zapisana dla", LessonNote.subjectLabel(it.subject, personal.styles), MaterialTheme.colorScheme.tertiary)
            }
            onEditNote?.let { action ->
                TextButton(onClick = action) { Text(if (userNote == null) "Dodaj notatkę" else "Edytuj notatkę") }
            }
            lesson.note?.takeIf { sub == null && lesson.groups.isNotEmpty() }?.let { Field("Uwaga", it) }
        }
    }
}

@Composable
private fun Field(label: String, value: String, valueColor: Color = Color.Unspecified, link: (() -> Unit)? = null, linkLabel: String? = null) {
    if (link == null) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = valueColor)
        }
        return
    }
    // Pole z planem (sala, nauczyciel): cały wiersz klikalny, strzałka po prawej.
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = linkLabel, onClick = link).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
