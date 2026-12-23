package pl.zse.bydgoszcz.elektron.presentation.subjects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import pl.zse.bydgoszcz.elektron.presentation.common.DialogButtons
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton
import pl.zse.bydgoszcz.elektron.presentation.common.LargeTitleBar
import pl.zse.bydgoszcz.elektron.presentation.common.PlanTabs
import pl.zse.bydgoszcz.elektron.presentation.common.SearchField
import pl.zse.bydgoszcz.elektron.presentation.common.crampedByKeyboard
import pl.zse.bydgoszcz.elektron.presentation.common.fieldShape
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectsScreen(onClose: () -> Unit, viewModel: SubjectsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    var teachers by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable(state.classId, teachers) { mutableStateOf<String?>(null) }

    val focus = LocalFocusManager.current
    ElektronScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val cramped = crampedByKeyboard()
            Column(if (cramped) Modifier.statusBarsPadding() else Modifier) {
                if (!cramped) {
                    LargeTitleBar(
                        title = "Nazwy i kolory",
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                            }
                        }
                    )
                    PlanTabs(listOf("Przedmioty", "Nauczyciele"), if (teachers) 1 else 0,
                        { teachers = it == 1 }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                }
                if (teachers && !state.loading) key(state.classId) {
                    val query by viewModel.teacherQuery.collectAsStateWithLifecycle()
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        SearchField(query, "Szukaj w całej szkole") { viewModel.teacherQuery.value = it }
                    }
                }
            }
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                DelayedLoading { CircularProgressIndicator() }
            }
        } else key(teachers, state.classId) {
            val query by viewModel.teacherQuery.collectAsStateWithLifecycle()
            val items = remember(state, query) {
                if (teachers) state.teachers.matching(query) else state.items
            }
            key(query) {
                NameList(items, teachers, searching = teachers && query.isNotBlank(), Modifier.padding(padding).imePadding()) {
                    focus.clearFocus()
                    viewModel.saveError.value = null
                    editing = it
                }
            }
        }
    }

    val current = (if (teachers) state.teachers.all else state.items).firstOrNull { it.key == editing }
    if (current != null) {
        EditSubjectDialog(
            item = current, teacher = teachers,
            error = saveError, saving = saving,
            onSave = { name, color -> viewModel.save(current.key, name, color, teachers) { editing = null } },
            onReset = { viewModel.save(current.key, null, null, teachers) { editing = null } },
            onDismiss = { if (!saving) { editing = null; viewModel.saveError.value = null } }
        )
    }
}

@Composable
private fun NameList(items: List<SubjectsViewModel.Item>, teachers: Boolean, searching: Boolean, modifier: Modifier, onEdit: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Rogi całej grupy i między wierszami.
    val (outer, inner) = if (LocalGlass.current == null) 18.dp to 5.dp else 24.dp to 10.dp
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = screenPadding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        item {
            val text = when {
                searching && items.isEmpty() -> "Nie znaleziono nauczyciela."
                searching -> "Cała szkoła"
                items.isEmpty() && teachers -> "Brak nauczycieli w planie Twoich grup."
                items.isEmpty() -> "Brak przedmiotów w planie klasy."
                teachers -> "Z Twoich lekcji"
                else -> "Zmiany dotyczą wszystkich grup przedmiotu."
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
        }
        items(items, key = { it.key }) { item ->
            val top = if (item == items.first()) outer else inner
            val bottom = if (item == items.last()) outer else inner
            val shape = RoundedCornerShape(top, top, bottom, bottom)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerHighest)
                    .then(glassBorder()?.let { Modifier.border(it, shape) } ?: Modifier)
                    .pressable(onClickLabel = "Edytuj nazwę") { onEdit(item.key) }
                    .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!teachers) ColorDot(item.style.color?.let { Color(it) }, size = 22)
                Column(Modifier.weight(1f)) {
                    Text(item.style.name ?: item.key, style = MaterialTheme.typography.bodyLarge)
                    val details = listOfNotNull(item.key.takeIf { item.style.name != null },
                        item.code?.takeIf { searching && it.isNotBlank() }).joinToString(" · ")
                    if (details.isNotEmpty()) {
                        Text(details, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                Icon(Icons.Outlined.Edit, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ColorDot(color: Color?, size: Int) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .then(if (color != null) Modifier.background(color) else Modifier.border(1.5.dp, outline, CircleShape))
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditSubjectDialog(
    item: SubjectsViewModel.Item, teacher: Boolean,
    error: String?, saving: Boolean,
    onSave: (String?, Long?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(item.key) { mutableStateOf(item.style.name ?: item.key) }
    var color by rememberSaveable(item.key) { mutableStateOf(item.style.color) }

    ElektronDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.key) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(
                    enabled = !saving,
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Nazwa w aplikacji") },
                    singleLine = true, shape = fieldShape(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!teacher) {
                    Spacer(Modifier.height(16.dp))
                    Text("Kolor", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ColorChoice(null, selected = color == null, label = "Bez koloru") { color = null }
                        SubjectStyles.PALETTE.forEachIndexed { i, c ->
                            val label = "Kolor " + (SubjectStyles.COLOR_NAMES.getOrNull(i) ?: "${i + 1}")
                            ColorChoice(c, selected = color == c, label = label) { color = c }
                        }
                    }
                }
            }
        },
        confirmButton = { ElektronTextButton(enabled = !saving, onClick = { onSave(name, color) }) { Text("Zapisz") } },
        dismissButton = {
            DialogButtons {
                if (!item.style.isDefault) ElektronTextButton(enabled = !saving, onClick = onReset) { Text("Przywróć") }
                ElektronTextButton(onClick = onDismiss) { Text("Anuluj") }
            }
        }
    )
}

@Composable
private fun ColorChoice(color: Long?, selected: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).pressable(onClick = onClick)
            .semantics { contentDescription = label; this.selected = selected },
        contentAlignment = Alignment.Center
    ) {
        ColorDot(color?.let { Color(it) }, size = 36)
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null,
                tint = when {
                    color == null -> MaterialTheme.colorScheme.onSurface
                    Color(color).luminance() > 0.18f -> Color.Black
                    else -> Color.White
                },
                modifier = Modifier.size(20.dp))
        }
    }
}
