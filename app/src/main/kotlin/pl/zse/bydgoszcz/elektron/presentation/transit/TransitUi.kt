package pl.zse.bydgoszcz.elektron.presentation.transit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material3.*
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import pl.zse.bydgoszcz.elektron.presentation.announcements.SearchText
import pl.zse.bydgoszcz.elektron.presentation.common.*
import pl.zse.bydgoszcz.elektron.presentation.common.PlanTabs
import pl.zse.bydgoszcz.elektron.presentation.common.crampedByKeyboard
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassIcons
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassWindow
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassGap
import pl.zse.bydgoszcz.elektron.presentation.common.hint
import pl.zse.bydgoszcz.elektron.presentation.common.rememberTitleSize
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.settings.RowDivider
import pl.zse.bydgoszcz.elektron.presentation.settings.SwitchRow

@Composable
fun TransitVisibilitySection(viewModel: TransitViewModel) {
    val state by viewModel.settings.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val error by viewModel.settingsError.collectAsStateWithLifecycle()
    // Wszystkie zakładki poza Ustawieniami, także Przejazdy (ten sam przełącznik co w sekcji Przejazdy -
    // dawniej brakowało jej tutaj, choć była na pasku).
    GroupedSection("Pasek nawigacji", icon = Icons.Outlined.SpaceDashboard,
        footer = hint("Przytrzymaj ikonę na dolnym pasku i przeciągnij ją, aby zmienić kolejność" +
            (if (state.preferences.moreEnabled) " albo upuść ją na „Więcej”." else ".") +
            " Ukryte ikony nie usuwają pozostałych sekcji z przesuwanych ekranów.")) {
        // "Więcej" na prawym końcu paska: Przejazdy, Ogłoszenia i Ustawienia w rozwijanym panelu (jak folder).
        SwitchRow("Przycisk „Więcej”", state.preferences.moreEnabled,
            enabled = state.ready && !state.failed && !saving,
            supporting = hint("Część ikon w rozwijanym panelu na prawym końcu paska - przeciągaj je jak w folderze")) { viewModel.setMoreEnabled(it) }
        RowDivider()
        bottomDestinationsForTransit(true).filter { it.route != "settings" }.forEachIndexed { index, destination ->
            if (index > 0) RowDivider()
            val checked = if (destination.route == "transit") state.preferences.visible else destination.route !in state.preferences.hiddenTabs
            SwitchRow(destination.label, checked,
                enabled = state.ready && !state.failed && !saving) { viewModel.setTabVisible(destination.route, it) }
        }
        if (state.failed) Text("Nie udało się odczytać ustawień paska.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StopPicker(viewModel: TransitViewModel, origin: Boolean = false, onDismiss: () -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()

    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val stale by viewModel.stale.collectAsStateWithLifecycle()
    val mapStops by (if (origin) viewModel.originStops else viewModel.matchingStops).collectAsStateWithLifecycle()
    val writeError by viewModel.settingsError.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history = if (origin) settings.preferences.recentOrigins else settings.preferences.recentDestinations
    val available = remember(mapStops, history) {
        if (history.isEmpty()) emptyMap()
        else {
            val keys = history.mapTo(HashSet()) { it.key }
            mapStops.asSequence().filter { it.key in keys }.take(keys.size).associateBy { it.key }
        }
    }
    val recent = remember(history, available, query) {
        val words = SearchText.normalize(query).split(' ').filter { it.isNotBlank() }
        history.map { available[it.key] ?: it }.filter { stop ->
            val name = SearchText.normalize(stop.name)
            words.all { it in name }
        }.take(5)
    }
    val page = remember(mapStops, recent) { stopPage(mapStops, recent) }
    // "Szkoła" na liście, gdy wyszukiwanie jest puste albo pasuje do tej nazwy.
    val schoolMatches = remember(query) {
        val words = SearchText.normalize(query).split(' ').filter { it.isNotBlank() }
        val name = SearchText.normalize("Szkoła najbliższe przystanki")
        words.all { it in name }
    }
    val choose: (TransitDestination) -> Unit = {
        if (origin) viewModel.selectOrigin(it, onDismiss) else viewModel.select(it, onDismiss)
    }
    var mapMode by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val pickerOwner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, pickerOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.loadStops()
            if (event == Lifecycle.Event.ON_STOP) viewModel.cancelLoad()
        }
        pickerOwner.lifecycle.addObserver(observer)
        if (pickerOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) viewModel.loadStops()
        onDispose { pickerOwner.lifecycle.removeObserver(observer); viewModel.cancelLoad() }
    }
    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val cramped = crampedByKeyboard()
        // Arkusz z mapy otwiera się nad tym oknem - w motywie "Szkło" widać przez niego właśnie ten wybór, nie ekran pod nim.
        // Tło także za klawiaturą - przy jej wysuwaniu nie prześwituje ekran pod oknem.
        GlassWindow { Scaffold(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding(), topBar = {
            if (!cramped) TopAppBar(title = {
                val font = MaterialTheme.typography.titleLarge
                Text(if (origin) "Przystanek przy szkole" else "Twój przystanek", style = font, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, autoSize = rememberTitleSize(font), modifier = Modifier.semantics { heading() })
            }, navigationIcon = {
                GlassIcons(Modifier.padding(start = glassGap(10.dp), end = glassGap(4.dp))) {
                    IconButton(onClick = onDismiss, enabled = !saving) { Icon(Icons.Filled.Close, "Zamknij wybór przystanku") }
                }
            })
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                val showMap = { focus.clearFocus(); keyboard?.hide(); mapMode = true }
                if (!cramped) {
                    if (LocalGlass.current != null) PlanTabs(listOf("Lista", "Mapa"), if (mapMode) 1 else 0,
                        { if (it == 1) showMap() else mapMode = false }, Modifier.fillMaxWidth())
                    else SecondaryTabRow(selectedTabIndex = if (mapMode) 1 else 0) {
                        Tab(selected = !mapMode, onClick = { mapMode = false }, text = { Text("Lista") })
                        Tab(selected = mapMode, onClick = showMap, text = { Text("Mapa") })
                    }
                }
                Spacer(Modifier.height(10.dp))
                SearchField(query, "Szukaj przystanku", enabled = !saving) { viewModel.query.value = it.take(200) }
                if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                if (stale) Text("Korzystasz z zapisanego katalogu. Nie udało się go odświeżyć.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (error != null || stale) {
                    PagingButton("Spróbuj ponownie", loading = loading, retry = true, enabled = !saving) { viewModel.loadStops(force = true) }
                }
                writeError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                if (!loading && mapStops.isEmpty() && recent.isEmpty() && !(origin && schoolMatches) && error == null) Text("Nie znaleziono przystanku. Spróbuj krótszej nazwy.",
                    Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (mapMode) {
                    hint(if (origin) "Dotknij znacznika, aby wybrać przystanek przy szkole. Mapa działa bez GPS."
                        else "Dotknij przystanku, z którego dojeżdżasz do szkoły. Mapa działa bez GPS.")?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Box(Modifier.weight(1f)) {
                        TransitMap(mapStops, if (origin) settings.preferences.preferredOrigin else settings.preferences.destination, saving, choose)
                    }
                } else LazyColumn(Modifier.weight(1f), state = key(query) { rememberLazyListState() },
                    contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recent.isNotEmpty()) {
                        item(key = "recent-header") { Text("Ostatnie", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface) }
                        // Przytrzymanie usuwa przystanek z ostatnich (wybrany przystanek zostaje wybrany).
                        items(recent, key = { "recent-${it.key}" }) { stop ->
                            ElektronCard(onClick = if (saving) null else ({ choose(stop) }), onClickLabel = "Wybierz przystanek",
                                onLongClick = if (saving) null else ({ viewModel.removeRecent(origin, stop.key) }),
                                onLongClickLabel = "Usuń z ostatnich", modifier = Modifier.animateItem()) {
                                Text(stop.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(16.dp))
                            }
                        }
                    }
                    if ((origin && schoolMatches) || ((origin || recent.isNotEmpty()) && page.stops.isNotEmpty())) item(key = "all-header") {
                        Text(if (origin) "Najbliżej szkoły" else "Wszystkie przystanki", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    // "Szkoła" (wszystkie przystanki najbliżej szkoły) jak zwykły przystanek - pierwszy na liście (dawniej osobny przycisk).
                    if (origin && schoolMatches) item(key = "school") {
                        ElektronCard(onClick = if (saving) null else ({ viewModel.selectOrigin(null, onDismiss) }), onClickLabel = "Wybierz najbliższe przystanki szkoły") {
                            Column(Modifier.padding(16.dp)) {
                                Text("Szkoła", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("Najbliższe przystanki szkoły" + if (settings.preferences.preferredOrigin == null && settings.preferences.schoolStopChosen) " · wybrane" else "",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(page.stops, key = { it.key }) { stop ->
                        ElektronCard(onClick = if (saving) null else ({ choose(stop) }), onClickLabel = "Wybierz przystanek") {
                            Text(stop.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                        }
                    }
                    if (page.more) item { Text("Wpisz dokładniejszą nazwę, aby zawęzić listę.", style = MaterialTheme.typography.bodySmall) }
                }
            }
        } }
    }
}

/** Co jeszcze wybrać w Przejazdach i czym jest „Szkoła”; null - oba przystanki są wybrane. */
internal fun stopChoiceHint(homeChosen: Boolean, schoolChosen: Boolean): String? {
    val school = "„Szkoła” to wszystkie przystanki najbliżej szkoły."
    return when {
        homeChosen && schoolChosen -> null
        homeChosen -> "Wybierz jeszcze przystanek przy szkole. $school"
        schoolChosen -> "Wybierz swój przystanek, np. przy domu."
        else -> "Wybierz dwa przystanki: swój, np. przy domu, i ten przy szkole. $school"
    }
}

internal data class StopPage(val stops: List<TransitDestination>, val more: Boolean)

internal fun stopPage(stops: List<TransitDestination>, recent: List<TransitDestination>): StopPage {
    val recentKeys = recent.mapTo(HashSet()) { it.key }
    val page = stops.asSequence().filterNot { it.key in recentKeys }.take(81).toList()
    return StopPage(page.take(80), page.size > 80)
}
