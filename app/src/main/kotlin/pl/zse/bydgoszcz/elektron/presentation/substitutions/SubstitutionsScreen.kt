package pl.zse.bydgoszcz.elektron.presentation.substitutions

import pl.zse.bydgoszcz.elektron.presentation.common.PagingButton
import androidx.compose.runtime.getValue
import pl.zse.bydgoszcz.elektron.presentation.common.SubstitutionContent
import android.content.Intent
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionsShare
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.alpha
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import pl.zse.bydgoszcz.elektron.presentation.common.revealWhen
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronCard
import pl.zse.bydgoszcz.elektron.presentation.common.LargeTitleBar
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.common.SchoolNoticeCard
import androidx.compose.material3.LocalTextStyle
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges
import androidx.compose.runtime.LaunchedEffect
import java.time.LocalDateTime
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronRefreshBox
import pl.zse.bydgoszcz.elektron.presentation.common.isAtTop
import pl.zse.bydgoszcz.elektron.presentation.common.rememberMessageListState
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.glass.quietIconColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubstitutionsScreen(
    /** Dotknięcie wiersza: plan na dzień zastępstwa i szczegóły tej lekcji (NavHost). */
    onOpenLesson: (LessonTarget) -> Unit = {},
    viewModel: SubstitutionsViewModel = hiltViewModel()
) {
    val visible = LocalScreenVisible.current
    DisposableEffect(viewModel, visible) {
        viewModel.setVisible(visible)
        onDispose { viewModel.setVisible(false) }
    }
    LifecycleStartEffect(viewModel) {
        viewModel.setStarted(true)
        onStopOrDispose { viewModel.setStarted(false) }
    }

    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val lastSuccess by viewModel.lastSuccess.collectAsStateWithLifecycle()
    val wasLoaded by viewModel.wasLoaded.collectAsStateWithLifecycle()
    val classKnown by viewModel.classKnown.collectAsStateWithLifecycle()
    val refreshMessage by viewModel.refreshMessage.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val list = rememberMessageListState(lastError, lastSuccess)
    val context = LocalContext.current
    LaunchedEffect(refreshMessage) {
        val message = refreshMessage ?: return@LaunchedEffect
        // Zapisany błąd jest już nad listą. Na dole ekranu powtarzamy go tylko wtedy, gdy początku listy nie widać albo
        // działa czytnik ekranu: czyta on komunikat z dołu, a tekstu dodanego do listy sam nie zapowiada.
        val saved = withTimeoutOrNull(1_000) { viewModel.lastError.first { it == message } } != null
        val spoken = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        if (!saved || spoken || !list.isAtTop(2)) snackbar.showSnackbar(message)
        viewModel.refreshMessage.value = null
    }
    val groups by viewModel.days.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val todayHidden by viewModel.todayHidden.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val otherGroups by viewModel.otherGroups.collectAsStateWithLifecycle()
    val showOtherGroups by viewModel.showOtherGroups.collectAsStateWithLifecycle()
    val marks by viewModel.marks.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val personal = LocalPersonalization.current
    fun share(items: List<Substitution>) {
        // Przedmiot w udostępnianym tekście z własną nazwą, bez sufiksu grupy ("ang-1/2" -> "ang").
        val text = SubstitutionsShare.text(items.map { it.copy(originalSubject = personal.subjectName(it.originalSubject)) })
        if (text.isBlank()) return
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
        }, "Udostępnij zastępstwa"))
    }
    val visibleItems = groups.flatMap { it.items + it.unassigned } + if (showOtherGroups) otherGroups else emptyList()

    ElektronScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { ElektronSnackbarHost(snackbar) },
        topBar = { LargeTitleBar(title = "Zastępstwa", scrollBehavior = scrollBehavior, actions = {
            IconButton(onClick = { share(visibleItems) }, enabled = visibleItems.isNotEmpty(), colors = IconButtonDefaults.iconButtonColors(
                contentColor = quietIconColor(), disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Icon(Icons.Filled.Share, contentDescription = "Udostępnij wszystkie widoczne zastępstwa")
            }
        }) }
    ) { padding ->
        ElektronRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            // Pusty stan też jest elementem LazyColumn — tylko przewijalna treść
            // pozwala pociągnąć w dół, żeby odświeżyć.
            LazyColumn(
                Modifier.fillMaxSize().revealWhen(ready),
                state = list,
                contentPadding = screenPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                lastError?.let { error -> item(key = "sync_error") {
                    // Niepełne dane szkoły - ostrzeżenie (lista jest aktualna, brakuje nietypowych wpisów).
                    val warning = IncompleteSchoolDataException.isWarning(error)
                    Text(error + if (wasLoaded && !warning) " Wyświetlam zapisane dane." else "",
                        color = if (warning) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        style = if (warning) MaterialTheme.typography.bodyMedium else LocalTextStyle.current,
                        modifier = Modifier.padding(top = 12.dp))
                } }
                lastSuccess?.let { at -> item(key = "freshness") {
                    // Jak "Sprawdzono 12:50" w Przejazdach (dawniej "Zastępstwa sprawdzono: 3.11, 12:49" w zakładce Zastępstwa).
                    Text("Sprawdzono " + DateTexts.past(
                        LocalDateTime.ofInstant(at, AppClock.schoolZone), AppClock.today()),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                if (groups.isEmpty() && isLoading && !isRefreshing) {
                    item(key = "loading") {
                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            DelayedLoading { CircularProgressIndicator() }
                        }
                    }
                } else if (groups.isEmpty()) {
                    item(key = "empty") {
                        // Przy zastępstwach innych grup bez wysokiego pustego pola - przycisk "Pokaż" był
                        // dawniej daleko w dole ekranu, za dużą pustą przerwą.
                        Box(if (otherGroups.isEmpty()) Modifier.fillParentMaxWidth().fillParentMaxHeight(0.75f)
                            else Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.EventAvailable, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp))
                                Spacer(Modifier.size(12.dp))
                                Text(if (!wasLoaded || !classKnown || lastError != null) "Brak potwierdzonych danych" else "Brak zastępstw", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (!wasLoaded || !classKnown || lastError != null) "Nie udało się potwierdzić braku zmian. Pociągnij w dół, aby spróbować ponownie."
                                    else if (todayHidden) "Dzisiejsze zastępstwa, które już minęły, są w planie lekcji."
                                    else if (otherGroups.isNotEmpty()) "Dla Twoich grup nie ma zaplanowanych zmian."
                                    else "Dla Twojej klasy nie ma zaplanowanych zmian.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 32.dp)
                                )
                            }
                        }
                    }
                }
                groups.forEach { group ->
                    item(key = "header_${group.date}") {
                        Text(
                            group.label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp).semantics { heading() }
                        )
                    }
                    // Kiedy szkoła ostatnio zmieniała stronę dla tego dnia - mały podpis, nie osobna informacja.
                    group.notice?.updated?.let { updated ->
                        item(key = "updated_${group.date}") {
                            Text(updated, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
                        }
                    }
                    group.notice?.takeIf { it.hasContent }?.let { notice ->
                        item(key = "notice_${group.date}") {
                            SchoolNoticeCard(notice)
                        }
                    }
                    if (group.items.isEmpty()) item(key = "none_${group.date}") {
                        // Dzień z samą informacją szkoły (albo z zastępstwami, które już minęły).
                        ElektronCard {
                            Text(group.emptyText, style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                    }
                    items(group.items, key = { it.id }) {
                        SubstitutionRow(it, onOpenLesson, { share(listOf(it)) }, Modifier, marks[it.id])
                    }
                    // Zajęcia łączone, dla których szkoła nie podała klasy - pod zastępstwami klasy, z wyjaśnieniem.
                    if (group.unassigned.isNotEmpty()) {
                        item(key = "unassigned_${group.date}") {
                            Column(Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp)) {
                                Text("Bez przypisanej klasy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() })
                                Text("Szkoła nie podała klasy. Sprawdź, czy te zastępstwa Cię nie dotyczą.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(group.unassigned, key = { "unassigned_${it.id}" }) {
                            val possible = it.id in group.possible
                            Column {
                                // Bez otwierania lekcji: tej lekcji nie ma w planie klasy - chyba że pasuje do lekcji ucznia.
                                SubstitutionRow(it, onOpenLesson.takeIf { possible }, { share(listOf(it)) }, Modifier.semantics(mergeDescendants = true) {
                                    stateDescription = if (possible) "Możliwe zastępstwo na Twojej lekcji" else "Zastępstwo bez przypisanej klasy"
                                }, marks[it.id])
                                if (possible) Text("Możliwe zastępstwo: ten nauczyciel uczy Cię na ${it.lessonNumber}. lekcji",
                                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp))
                            }
                        }
                    }
                }
                // Zastępstwa innych grup klasy: domyślnie ukryte, na żądanie przygaszone.
                if (otherGroups.isNotEmpty()) {
                    item(key = "other_toggle") {
                        Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            PagingButton(
                                if (showOtherGroups) "Ukryj zastępstwa innych grup"
                                else "Pokaż zastępstwa innych grup (${otherGroups.size})",
                                earlier = showOtherGroups, onClick = viewModel::toggleOtherGroups
                            )
                        }
                    }
                    if (showOtherGroups) {
                        items(otherGroups, key = { "other_${it.id}" }) {
                            // Okno szczegółów otworzy się tylko, jeśli ta lekcja jest w Twoim planie
                            // (po filtrze grup) - inaczej sam plan na ten dzień.
                            SubstitutionRow(it, onOpenLesson, { share(listOf(it)) }, Modifier.alpha(0.72f).semantics(mergeDescendants = true) {
                                stateDescription = "Zastępstwo innej grupy"
                            }, marks[it.id])
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun SubstitutionRow(
    s: Substitution,
    /** null - bez otwierania lekcji (zastępstwo bez klasy, nie ma go w planie). */
    onOpenLesson: ((LessonTarget) -> Unit)?,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    /** Nowe albo zmienione od poprzedniego otwarcia zakładki; null - bez zmian. */
    mark: SubstitutionChanges.Mark? = null
) {
    ElektronCard(
        // Cały wiersz jako jeden element dla TalkBack (także gdy wołający podał własny modyfikator).
        modifier = Modifier.semantics(mergeDescendants = true) {}.then(modifier),
        onClick = onOpenLesson?.let { open -> { open(LessonTarget(s.date, s.lessonNumber)) } },
        onClickLabel = if (onOpenLesson != null) "Otwórz szczegóły lekcji" else null,
        onLongClick = onShare, onLongClickLabel = "Udostępnij zastępstwo"
    ) {
        SubstitutionContent(s, mark = mark)
    }
}
