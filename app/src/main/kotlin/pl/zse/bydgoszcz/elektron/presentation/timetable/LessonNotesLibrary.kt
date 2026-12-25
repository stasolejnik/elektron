package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSheet
import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.ElektronActivity
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTonalButton

/** Dostęp również do notatek ze starych lub usuniętych z planu lekcji. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonNotesLibrary(notes: List<LessonNote>, viewModel: LessonNotesViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = rememberNow().value.toLocalDate()
    val sortedNotes = remember(notes, today) { notes.sortedWith(compareBy<LessonNote> { it.date < today }
        .thenBy { if (it.date < today) -it.date.toEpochDay() else it.date.toEpochDay() }.thenBy { it.number }) }
    var deleting by remember { mutableStateOf<LessonNote?>(null) }
    val error by viewModel.error.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.clearError() }
    ElektronSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Moje notatki", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() }) }
            if (deleting == null) error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (notes.isEmpty()) item {
                Text(listOfNotNull("Brak notatek w wybranej klasie.",
                    hint("Przytrzymaj przyszłą lekcję w planie, aby dodać pierwszą.")).joinToString(" "))
            }
            items(sortedNotes, key = { it.key }) { note ->
                LessonNoteCard(note, enabled = !saving, onDelete = {
                    viewModel.clearError()
                    deleting = note
                }) {
                    onDismiss()
                    context.startActivity(Intent(context, ElektronActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(LessonLinks.EXTRA_LESSON, LessonLinks.deepLink(LessonTarget(note.date, note.number)))
                    })
                }
            }
        }
    }
    deleting?.let { note ->
        val changed = notes.none { it.key == note.key && it.revision == note.revision }
        val close = { if (!saving) { viewModel.clearError(); deleting = null } }
        ElektronDialog(
            onDismissRequest = close,
            title = { Text("Usunąć notatkę?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${LessonNote.subjectLabel(note.subject, LocalPersonalization.current.styles)} · ${note.date.format(DateTexts.FULL)}")
                    val problem = error ?: if (changed && !saving) "Notatka się zmieniła. Sprawdź ją ponownie." else null
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                ElektronTextButton(onClick = { viewModel.delete(note) { deleting = null } }, enabled = !saving && !changed, destructive = true) {
                    Text("Usuń")
                }
            },
            dismissButton = { ElektronTextButton(onClick = close, enabled = !saving) { Text("Anuluj") } }
        )
    }
}

@Composable
internal fun LessonNoteCard(note: LessonNote, enabled: Boolean, onDelete: () -> Unit, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val subject = LessonNote.subjectLabel(note.subject, LocalPersonalization.current.styles)
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh), border = glassBorder()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(subject, style = MaterialTheme.typography.titleMedium)
                Text("${note.date.format(DateTexts.FULL)} · ${note.number}. lekcja",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            SelectionContainer { Text(note.text, style = MaterialTheme.typography.bodyLarge) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    ElektronTonalButton(onClick = onOpen, enabled = enabled, shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Otwórz w planie")
                    }
                }
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(Icons.Outlined.DeleteOutline, "Usuń notatkę · $subject", modifier = Modifier.size(21.dp), tint = colors.error)
                }
            }
        }
    }
}
