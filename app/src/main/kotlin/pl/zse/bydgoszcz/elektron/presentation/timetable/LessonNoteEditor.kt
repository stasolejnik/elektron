package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.text.selection.SelectionContainer
import pl.zse.bydgoszcz.elektron.presentation.common.rememberCopyText
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonNoteEditor(lesson: Lesson, state: LessonNotesViewModel.State,
    viewModel: LessonNotesViewModel, onDismiss: () -> Unit) {
    val note = state.notes.firstOrNull { it.key == LessonNote.key(lesson) }
    val text by viewModel.editorText.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var truncated by rememberSaveable(lesson.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val now by rememberNow()
    val dirty = text != note?.text.orEmpty()
    val dismiss = { if (!saving) { if (dirty) confirmDiscard = true else onDismiss() } }
    val available by viewModel.editorAvailable.collectAsStateWithLifecycle()
    val sheetState = rememberNoteSheetState(dirty, saving) { confirmDiscard = true }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Notatka do lekcji", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(lesson.groups.mapNotNull { LocalPersonalization.current.subjectName(it.subject) }.distinct().joinToString(" / ").ifBlank { "Lekcja" },
                style = MaterialTheme.typography.titleMedium)
            Text("${lesson.date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))} · ${lesson.number}. lekcja · ${lesson.timeFrom}",
                style = MaterialTheme.typography.bodyMedium)
            if (note != null && note.subject != LessonNote.subject(lesson)) Text(
                "Plan tej lekcji się zmienił. Notatka była zapisana dla: ${LessonNote.subjectLabel(note.subject, LocalPersonalization.current.styles)}.", color = MaterialTheme.colorScheme.tertiary)
            OutlinedTextField(value = text, onValueChange = { proposed ->
                truncated = proposed.length > LessonNote.MAX_LENGTH
                viewModel.editText(limitNoteEdit(text, proposed))
            },
                label = { Text("Twoja notatka") }, placeholder = { Text("Np. powtórzyć rozdział 3") },
                minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(), enabled = !saving,
                supportingText = {
                    Text(if (truncated) "Limit ${LessonNote.MAX_LENGTH} znaków. Wstawiono tylko tyle, ile się mieści."
                        else "${text.length}/${LessonNote.MAX_LENGTH}")
                })
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                val copyText = rememberCopyText()
                TextButton(onClick = { copyText(text) }) { Text("Kopiuj szkic") }
            }
            val status = when {
                !LessonNote.canEdit(lesson, now) -> "Lekcja już się zaczęła. Przypomnienie nie zostanie wysłane."
                !state.enabled -> hint("Przypomnienia włączysz w Ustawieniach → Powiadomienia.")
                else -> null
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                if (note != null) TextButton(onClick = { confirmDelete = true }, enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Usuń") }
                TextButton(onClick = dismiss, enabled = !saving) { Text("Anuluj") }
                Button(onClick = { viewModel.save(lesson, text, onDismiss) }, enabled = !saving && available && text.isNotBlank() && dirty) {
                    Text(if (saving) "Zapisuję…" else "Zapisz")
                }
            }
        }
    }
    if (confirmDelete && note != null) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Usunąć notatkę?") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; viewModel.delete(note, onDismiss) }) { Text("Usuń", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } })
    if (confirmDiscard) AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text("Odrzucić niezapisane zmiany?") },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text("Odrzuć", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Wróć do notatki") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberNoteSheetState(dirty: Boolean, saving: Boolean, onDiscard: () -> Unit): SheetState {
    val confirm = rememberNoteSheetConfirmation(dirty, saving, onDiscard)
    return rememberExpandedSheetState(confirm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberNoteSheetConfirmation(dirty: Boolean, saving: Boolean, onDiscard: () -> Unit): (SheetValue) -> Boolean {
    val latestDirty by rememberUpdatedState(dirty)
    val latestSaving by rememberUpdatedState(saving)
    val latestDiscard by rememberUpdatedState(onDiscard)
    // Material 3 keys rememberSaveable by this callback. A new callback on every edit
    // recreates the sheet in Hidden state and starts its opening animation again.
    val confirm: (SheetValue) -> Boolean = remember {
        { target ->
            if (target == SheetValue.Hidden && (latestSaving || latestDirty)) {
                if (!latestSaving) latestDiscard()
                false
            } else true
        }
    }
    return confirm
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RestoredNoteDraft(viewModel: LessonNotesViewModel) {
    val text by viewModel.editorText.collectAsStateWithLifecycle()
    val copyText = rememberCopyText()
    var discard by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = { discard = true }, sheetState = rememberNoteSheetState(true, false) { discard = true }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Zachowany szkic notatki", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text("Nie udało się odnaleźć lekcji. Skopiuj treść, zanim odrzucisz szkic.")
            SelectionContainer { Text(text) }
            FlowRow {
                TextButton(onClick = { copyText(text) }) { Text("Kopiuj szkic") }
                TextButton(onClick = { discard = true }) { Text("Odrzuć szkic", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Odrzucić zachowany szkic?") },
        confirmButton = { TextButton(onClick = { viewModel.closeEditor() }) { Text("Odrzuć", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Wróć") } })
}

/** Skróć wstawiany fragment, bez kasowania końca istniejącej notatki ani rozcinania emoji. */
internal fun limitNoteEdit(previous: String, proposed: String): String {
    if (proposed.length <= LessonNote.MAX_LENGTH) return proposed
    val prefix = previous.commonPrefixWith(proposed).length
    val suffix = previous.substring(prefix).commonSuffixWith(proposed.substring(prefix))
    val end = LessonNote.MAX_LENGTH - suffix.length
    val safeEnd = if (end > 0 && proposed[end - 1].isHighSurrogate()) end - 1 else end
    return proposed.take(safeEnd) + suffix
}
