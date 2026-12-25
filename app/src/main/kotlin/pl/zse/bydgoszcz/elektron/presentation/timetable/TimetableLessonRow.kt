package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.SubstitutionNote
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import java.time.LocalTime
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material3.Icon
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNumber
import androidx.compose.foundation.combinedClickable
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.BorderStroke
import pl.zse.bydgoszcz.elektron.domain.model.JointGroups
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.narrowRows
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import androidx.compose.foundation.layout.widthIn
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import androidx.compose.foundation.ExperimentalFoundationApi
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder
import androidx.compose.foundation.shape.CircleShape
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/** Mała plakietka grupy przy nazwie przedmiotu, np. "Grupa 2". */
@Composable
private fun GroupBadge(text: String) {
    Surface(
        shape = if (LocalGlass.current == null) RoundedCornerShape(6.dp) else CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.padding(start = 6.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

private val INITIAL_SPACE = Regex("^(\\p{Lu}\\.) ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LessonRow(lesson: Lesson, badge: String?, now: LocalTime?, modifier: Modifier = Modifier, userNote: LessonNote? = null, onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val personal = LocalPersonalization.current
    val sub = lesson.substitution?.let(personal.teachers::substitution)
    val bg = if (sub != null) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (sub != null) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onSurface
    val originalSubject = lesson.groups.firstOrNull()?.subject
    val look = personal.look
    // Własny kolor przedmiotu wyróżnia numer w planie i szczegółach.
    val subjectColor = if (sub == null) personal.subjectColor(originalSubject) else null

    // Jeden zegar na ekran. Przy podglądzie dnia wolnego nie pokazujemy postępu.
    val ongoing = now != null && LessonClock.isOngoing(lesson, now)
    val accent = MaterialTheme.colorScheme.primary
    // Wyróżnienia (obramowanie, pasek postępu, "zostało", plakietki, notatka) w kolorze karty:
    // na pomarańczowej karcie zastępstwa akcent aplikacji (np. turkus) gryzł się z tłem.
    val emphasis = if (sub != null) fg else accent
    // Trwającą lekcję widać po obramowaniu, pasku i "zostało X min" - bez powtórzonego "Trwa teraz".
    val shownBadge = badge?.takeUnless { ongoing }
    // Duże litery albo wąski telefon: godziny pod przedmiotem zamiast w kolumnie po prawej, a przedmiot oraz sala
    // i nauczyciel do 2 linii na całą szerokość karty. Kolumna godzin zabierała wtedy ok. 40% szerokości i z nauczyciela
    // zostawało "M. K…", a "informatyka" łamała się w środku.
    val narrow = narrowRows()
    val lines = if (narrow) 2 else 1
    val timeColor = if (sub != null) fg.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
    @Composable fun Times(alignment: Alignment.Horizontal, modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = alignment) {
        // Obie godziny w jednej linii, np. "08:00-08:45".
        Text("${lesson.timeFrom}-${lesson.timeTo}",
            style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false,
            color = timeColor)
        val left = if (ongoing) LessonClock.minutesCeil(now, lesson.timeTo) else null
        if (left != null) {
            Text("zostało $left min",
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, softWrap = false,
                color = emphasis, modifier = Modifier.padding(top = 2.dp))
        }
    }

    Card(modifier = modifier.fillMaxWidth().padding(vertical = 1.dp)
            .then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.large).combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Dodaj lub edytuj notatkę") else Modifier)
            .semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = bg),
        border = when {
            ongoing -> BorderStroke(1.5.dp, emphasis)
            sub == null && (lesson.possibleSubstitutions.isNotEmpty() || lesson.moved != null) -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
            else -> glassBorder()
        }) {
      Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LessonNumber(lesson.number, current = ongoing, substitution = sub != null, subjectColor = subjectColor)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                if (sub != null) {
                    Text(if (SubstitutionDisplay.freesLesson(sub)) SubstitutionDisplay.cancellationLabel(lesson, sub)
                        else listOfNotNull("Zastępstwo", SubstitutionDisplay.onlyGroup(lesson, sub)?.let { "grupa $it" }).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall, color = fg)
                    // Zastępstwo w widoku dnia: najpierw lekcja na zastępstwie ("edukacja zdrowotna") albo informacja
                    // szkoły ("Zajęcia w auli"), pod nią nauczyciel; bez nich - nauczyciel, który zastępuje, i sala.
                    Text(SubstitutionDisplay.headline(sub, infoFirst = true), style = MaterialTheme.typography.titleMedium, color = fg,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    SubstitutionDisplay.place(sub, infoFirst = true)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = fg)
                    }
                    val forLine = buildString {
                        append("Za: ")
                        // Przedmiot grupy, której dotyczy zmiana, a nie pierwszej z lekcji.
                        personal.subjectName(LessonGroups.subjectFor(sub, lesson.groups))?.let { append("$it · ") }
                        append(TeacherNames.display(sub.originalTeacher))
                    }
                    Text(forLine, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
                    if (sub.fromNotes) Text(SubstitutionDisplay.FROM_NOTES_LABEL, style = MaterialTheme.typography.bodySmall,
                        color = fg.copy(alpha = 0.8f))
                    SubstitutionDisplay.otherGroups(lesson).forEach {
                        Text(SubstitutionDisplay.groupChange(personal.teachers.substitution(it)), style = MaterialTheme.typography.bodySmall, color = fg)
                    }
                } else {
                    // Każda grupa: pogrubiona nazwa przedmiotu (bez sufiksu grupy z Optivum)
                    // + plakietka grupy, pod spodem sala i nauczyciel szarą czcionką.
                    lesson.groups.forEachIndexed { i, g ->
                        if (i > 0) Spacer(Modifier.height(3.dp))
                        val parsed = LessonGroups.parse(g.subject)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(personal.subjectName(g.subject) ?: "Lekcja",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            parsed?.label?.let { GroupBadge(LessonGroups.displayLabel(it)) }
                        }
                        // Zajęcia łączone ("wf-j2 #1AF") nie mają na stronie nauczyciela -
                        // zamiast niego "łączona z 1A".
                        val teacherOrJoint = personal.teachers.teacher(g)
                            ?: JointGroups.describe(g.classRef, lesson.className)
                        val meta = listOfNotNull(
                            g.room?.takeIf { look.showRoom }?.let { Rooms.label(it) },
                            // Inicjał przyklejony do nazwiska: "J. Siepniewska-Stańczyk" nie łamie się po "J.".
                            teacherOrJoint?.takeIf { look.showTeacher }?.replace(INITIAL_SPACE, "$1\u00A0")
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = lines, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // "Nauczyciel nieobecny" ze strony planu - jak informacje o zastępstwach, nie jak błąd.
                    lesson.note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Medium)
                    }
                    // Wpis bez klasy pasujący nauczycielem i numerem lekcji: wskazówka, nie pewne zastępstwo -
                    // karta zostaje zwykła, tylko z obramowaniem i dopiskiem w kolorze zastępstw.
                    lesson.possibleSubstitutions.firstOrNull()?.let { p ->
                        Text("Możliwe zastępstwo: ${SubstitutionDisplay.headline(personal.teachers.substitution(p), infoFirst = true)}",
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.tertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                // Skrócone lekcje / zawieszone zajęcia z informacji szkoły: krótki dopisek, wyjaśnienie w nagłówku dnia.
                lesson.shortened?.let(ShortenedLessons::rowLabel)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                        color = if (sub != null) fg.copy(alpha = 0.8f) else MaterialTheme.colorScheme.tertiary)
                }
                userNote?.let {
                    Row(Modifier.padding(top = 4.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.StickyNote2, contentDescription = "Notatka", tint = emphasis,
                            modifier = Modifier.padding(top = 1.dp, end = 4.dp).size(16.dp))
                        Text(it.text, style = MaterialTheme.typography.bodySmall, color = emphasis,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                shownBadge?.let {
                    Text(it,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = emphasis,
                        modifier = Modifier.padding(top = 2.dp))
                }
                if (narrow) Times(Alignment.Start, Modifier.padding(top = 2.dp))
            }
            // Szerokość według treści (min. 52 dp). Dawniej sztywne 52 dp: przy większej czcionce
            // systemowej godziny były ucinane ("09:5…").
            if (!narrow) Times(Alignment.End, Modifier.align(Alignment.Top).widthIn(min = 52.dp).padding(start = 8.dp, top = 2.dp))
        }
        if (sub != null) SubstitutionNote(sub, fg, fg)
        if (ongoing) {
            LinearProgressIndicator(
                progress = { LessonClock.progress(lesson.timeFrom, lesson.timeTo, now) },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = emphasis,
                trackColor = emphasis.copy(alpha = 0.15f),
                drawStopIndicator = {},
                gapSize = 0.dp
            )
        }
      }
    }
}
