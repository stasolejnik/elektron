package pl.zse.bydgoszcz.elektron.presentation.groups

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import pl.zse.bydgoszcz.elektron.presentation.common.revealWhen
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import pl.zse.bydgoszcz.elektron.presentation.common.DialogText
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronCard
import pl.zse.bydgoszcz.elektron.presentation.common.LargeTitleBar
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.runtime.saveable.rememberSaveable
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronOutlinedButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronChip
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSwitch
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTopInset
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Wybór grup zajęciowych.
 * [asSetupStep] = true: krok po wyborze klasy (bez strzałki wstecz, przycisk "Dalej").
 * [asSetupStep] = false: podstrona Ustawień - zmiany w szkicu, "Zapisz" albo "Anuluj";
 *   wyjście (strzałka, gest wstecz) z niezapisanymi zmianami pyta, czy je odrzucić.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    asSetupStep: Boolean,
    onClose: () -> Unit = {},
    viewModel: GroupsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    LaunchedEffect(state.classId) { viewModel.startEditing(state.classId) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = { if (state.hasChanges) { confirmDiscard = true } else { viewModel.cancel(onClose) } }
    BackHandler(enabled = !asSetupStep) { leave() }
    if (confirmDiscard) {
        ElektronDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Odrzucić zmiany?") },
            text = { DialogText("Wybrane grupy nie zostały zapisane.") },
            confirmButton = {
                ElektronTextButton(onClick = { confirmDiscard = false; viewModel.cancel(onClose) }, destructive = true) { Text("Odrzuć") }
            },
            dismissButton = { ElektronTextButton(onClick = { confirmDiscard = false }) { Text("Wróć do edycji") } }
        )
    }

    ElektronScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTitleBar(
                title = "Twoje grupy",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (!asSetupStep) {
                        IconButton(onClick = leave) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (asSetupStep) {
                BottomActions {
                    ElektronButton(
                        onClick = { viewModel.finish(onClose) },
                        enabled = !saving && state.status != GroupsViewModel.Status.LOADING,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 52.dp)
                    ) {
                        Text(if (state.status == GroupsViewModel.Status.FAILED) "Pomiń na razie" else "Dalej",
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else if (state.status == GroupsViewModel.Status.READY) {
                // Ustawienia: Anuluj / Zapisz.
                BottomActions {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ElektronOutlinedButton(
                            onClick = leave,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                        ) { Text("Anuluj", style = MaterialTheme.typography.titleMedium) }
                        ElektronButton(
                            onClick = { viewModel.finish(onClose) },
                            enabled = !saving && state.hasChanges,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                        ) { Text("Zapisz", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        val top = LocalTopInset.current
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = top).padding(16.dp)) }
        // Komunikat stoi pod paskiem tytułu, więc lista zaczyna się już bez jego odstępu.
        CompositionLocalProvider(LocalTopInset provides if (saveError == null) top else 0.dp) {
        AnimatedContent(
            targetState = state.status,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "groupsStatus",
            modifier = Modifier.weight(1f).revealWhen(state.ready)
        ) { status ->
            when (status) {
                GroupsViewModel.Status.LOADING -> CenterMessage(loading = true,
                    title = "Pobieram plan lekcji…",
                    body = "Sprawdzam, które zajęcia mają podział na grupy.")
                GroupsViewModel.Status.NO_GROUPS -> CenterMessage(
                    title = "Brak podziału na grupy",
                    body = "W planie Twojej klasy nie ma zajęć z podziałem. Wszystkie lekcje będą widoczne.")
                GroupsViewModel.Status.FAILED -> CenterMessage(
                    title = "Nie udało się pobrać planu",
                    body = "Grupy możesz ustawić później w Ustawieniach.",
                    actionLabel = if (state.retrying) null else "Spróbuj ponownie",
                    onAction = viewModel::retry)
                GroupsViewModel.Status.READY -> SubjectList(state, viewModel::setChoice, viewModel::applyDivision)
            }
        }
        }
        }
    }
}

/** Przyciski na dole ekranu. W motywie "Szkło" lista przechodzi pod nimi i gaśnie do koloru tła tuż nad nimi. */
@Composable
private fun BottomActions(content: @Composable () -> Unit) {
    val background = MaterialTheme.colorScheme.background
    if (LocalGlass.current == null) Surface(color = background, content = content)
    else Box(Modifier.drawBehind {
        val above = 28.dp.toPx()
        val full = size.height + above
        drawRect(Brush.verticalGradient(0f to background.copy(alpha = 0f), (above + 8.dp.toPx()) / full to background.copy(alpha = 0.97f),
            1f to background, startY = -above, endY = size.height), Offset(0f, -above), Size(size.width, full))
    // Dotyk obok przycisków nie trafia w wygaszoną listę.
    }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) { content() }
}

@Composable
private fun SubjectList(
    state: GroupsViewModel.State,
    onChoice: (String, String?) -> Unit,
    onDivision: (String, String?) -> Unit
) {
    val divisions = remember(state.subjects) { LessonGroups.divisions(state.subjects) }
    // Religia jest w szybkim wyborze - poniżej tylko wtedy, gdy ma kilka grup do wyboru.
    val religion = remember(state.subjects) { state.subjects.filter { LessonGroups.isReligion(it.base) } }
    val customizable = remember(state.subjects) {
        LessonGroups.orderForCustomizing(state.subjects).filterNot { LessonGroups.isReligion(it.base) && it.isToggle }
    }
    val intro = listOfNotNull(hint("Wybierz swoje grupy. Lekcje bez podziału są widoczne zawsze."),
        state.className?.let { "Klasa: $it" }).joinToString("\n")
    val severalHint = hint("Przy trzech i więcej grupach możesz wybrać kilka.")
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (intro.isNotEmpty()) item(key = "intro") {
            Text(
                intro,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        if (divisions.isNotEmpty() || religion.isNotEmpty()) {
            item(key = "quick_title") { SectionLabel("Szybki wybór") }
            items(divisions, key = { "div_${it.key}" }) { division ->
                DivisionCard(
                    division = division,
                    selected = LessonGroups.selectedDivisionOption(division, state.subjects, state.selections),
                    onSelect = { option -> onDivision(division.key, option) }
                )
            }
            // Religia pod podziałami (w tym grupami WF).
            if (religion.isNotEmpty()) item(key = "religion") {
                val attending = religion.map { state.selections[it.base] != LessonGroups.NONE }.distinct().singleOrNull()
                ReligionCard(attending) { attend -> religion.forEach { onChoice(it.base, if (attend) null else LessonGroups.NONE) } }
            }
            item(key = "each_title") { SectionLabel("Dostosuj osobno") }
            if (severalHint != null && customizable.any { it.labels.size >= 3 }) item(key = "each_hint") {
                Text(severalHint,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            }
        }
        items(customizable, key = { "subject_${it.base}" }) { subject ->
            SubjectCard(subject, state.selections[subject.base]) { onChoice(subject.base, it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectCard(
    subject: LessonGroups.DividedSubject,
    selection: String?,
    onChoice: (String?) -> Unit
) {
    // Własne nazwy przedmiotów (Ustawienia -> Przedmioty) także tutaj; zapis grup po kluczu ze strony szkoły.
    val personal = LocalPersonalization.current
    ElektronCard {
        Column(Modifier.padding(16.dp)) {
            if (subject.isToggle) {
                // Jedna grupa (np. religia 1/1) — tylko "chodzę / nie chodzę".
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(personal.subjectName(subject.base) ?: subject.base, style = MaterialTheme.typography.titleMedium)
                        Text("Pokazuj te zajęcia w planie", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ElektronSwitch(
                        modifier = Modifier.semantics { contentDescription = "Pokazuj w planie: ${subject.base}" },
                        checked = selection != LessonGroups.NONE,
                        onCheckedChange = { on -> onChoice(if (on) null else LessonGroups.NONE) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedThumbColor = Color.White,
                            checkedBorderColor = Color.Transparent,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            } else {
                // Tryb kilku grup: włączony przyciskiem albo gdy zapisany wybór ma już kilka grup.
                var several by rememberSaveable(subject.base) {
                    mutableStateOf(selection?.let(LessonGroups::labelsOf).orEmpty().size > 1)
                }
                Text(personal.subjectName(subject.base) ?: subject.base, style = MaterialTheme.typography.titleMedium)
                Text(
                    when (selection) {
                        null -> "Widoczne wszystkie grupy"
                        LessonGroups.NONE -> "Nie chodzisz na te zajęcia"
                        else -> if (LessonGroups.labelsOf(selection).size > 1) "Twoje grupy: ${LessonGroups.describeChoice(selection)}"
                            else "Twoja grupa: ${LessonGroups.describeChoice(selection)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // "Wszystkie" = chodzisz na wszystkie grupy (np. 1/2 i 2/2) — wszystkie widoczne.
                    ChoiceChip("Wszystkie", selection == null) { onChoice(null) }
                    // Dotknięcie grupy przełącza na nią (jak dotąd). Kilka grup naraz - osobnym trybem, tylko
                    // przy co najmniej 3 grupach: przy dwóch obie znaczą to samo co "Wszystkie".
                    val chosen = selection?.let(LessonGroups::labelsOf).orEmpty()
                    subject.labels.forEach { label ->
                        ChoiceChip(LessonGroups.displayLabel(label), label in chosen, multiple = several) {
                            onChoice(if (several) LessonGroups.toggleLabel(selection?.takeIf { it != LessonGroups.NONE }, label, subject.labels)
                                else if (selection == label) null else label)
                        }
                    }
                    ChoiceChip("Nie chodzę", selection == LessonGroups.NONE) {
                        onChoice(if (selection == LessonGroups.NONE) null else LessonGroups.NONE)
                    }
                }
                if (subject.labels.size >= 3) {
                    ElektronTextButton(onClick = {
                        // Wyjście z trybu kilku grup zostawia jedną (pierwszą z wybranych).
                        if (several && LessonGroups.labelsOf(selection ?: "").size > 1)
                            onChoice(subject.labels.firstOrNull { it in LessonGroups.labelsOf(selection!!) })
                        several = !several
                    }) {
                        Text(if (several) "Wybieraj jedną grupę" else "Wybierz kilka grup")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, multiple: Boolean = false, onClick: () -> Unit) {
    ElektronChip(
        modifier = Modifier.semantics {
            role = if (multiple) Role.Checkbox else Role.RadioButton
            if (label.toIntOrNull() != null) contentDescription = "Grupa $label"
        },
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

@Composable
private fun CenterMessage(
    title: String,
    body: String,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding(32.dp, 32.dp, 32.dp)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) DelayedLoading { CircularProgressIndicator() }
            else Icon(Icons.Outlined.Groups, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null) {
                Spacer(Modifier.height(16.dp))
                ElektronOutlinedButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp).semantics { heading() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReligionCard(attending: Boolean?, onSelect: (Boolean) -> Unit) {
    ElektronCard {
        Column(Modifier.padding(16.dp)) {
            Text("Religia", style = MaterialTheme.typography.titleMedium)
            hint("Lekcje religii w planie")?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Chodzę", attending == true) { onSelect(true) }
                ChoiceChip("Nie chodzę", attending == false) { onSelect(false) }
            }
        }
    }
}

/** Jeden typ podziału (np. "Podział na 2 grupy": Wszystkie · 1/2 · 2/2) dla wszystkich jego przedmiotów. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivisionCard(division: LessonGroups.Division, selected: String?, onSelect: (String?) -> Unit) {
    val personal = LocalPersonalization.current
    ElektronCard {
        Column(Modifier.padding(16.dp)) {
            Text(division.title, style = MaterialTheme.typography.titleMedium)
            Text(division.subjects.joinToString(", ") { personal.subjectName(it) ?: it }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Wszystkie", selected == "") { onSelect(null) }
                division.options.forEach { option ->
                    // Ułamki jak w planie szkoły ("1/2"), grupy literowe numerem ("j1" -> "1").
                    val label = if ('/' in option) option else (LessonGroups.labelNumber(option)?.toString() ?: option)
                    ChoiceChip(label, selected == option) { onSelect(option) }
                }
            }
        }
    }
}
