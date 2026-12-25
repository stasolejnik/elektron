package pl.zse.bydgoszcz.elektron.presentation.dashboard

import androidx.compose.runtime.getValue
import pl.zse.bydgoszcz.elektron.presentation.common.SubstitutionContent
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import pl.zse.bydgoszcz.elektron.presentation.common.revealWhen
import pl.zse.bydgoszcz.elektron.presentation.common.UpdateActions
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import pl.zse.bydgoszcz.elektron.domain.repository.AppUpdate
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.foundation.background
import coil3.request.ImageRequest
import coil3.request.crossfade
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.model.JointGroups
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronCard
import pl.zse.bydgoszcz.elektron.presentation.common.LargeTitleBar
import pl.zse.bydgoszcz.elektron.presentation.common.SectionTitle
import java.time.format.DateTimeFormatter
import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.SchoolDayEnd
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.TeacherNames
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.presentation.common.SchoolNoticeCard
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.runtime.remember
import pl.zse.bydgoszcz.elektron.presentation.common.glass.cardImage
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronRefreshBox
import pl.zse.bydgoszcz.elektron.presentation.common.rememberMessageListState
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    /** Dotknięcie karty najbliższej lekcji - przejście do planu na dzień tej lekcji (null - brak lekcji, dzień startowy). */
    onOpenTimetable: (LocalDate?) -> Unit = {},
    /** Dotknięcie zastępstwa - przejście do zakładki Zastępstwa. */
    onOpenSubstitutions: () -> Unit = {},
    onOpenTransit: () -> Unit = {},
    /** Dotknięcie ogłoszenia - podgląd w aplikacji (zakładka Ogłoszenia: ulubione, treść offline). */
    onOpenAnnouncement: (String) -> Unit = {},
    transitViewModel: TransitViewModel = hiltViewModel(),
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val visible = LocalScreenVisible.current
    DisposableEffect(viewModel, visible) {
        viewModel.setVisible(visible)
        onDispose { viewModel.setVisible(false) }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val transitSettings by transitViewModel.settings.collectAsStateWithLifecycle()
    val transitDirection by transitViewModel.commute.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    ElektronScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { LargeTitleBar(title = "Strona główna", scrollBehavior = scrollBehavior) }
    ) { padding ->
        ElektronRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().revealWhen(state.ready),
                state = rememberMessageListState(state.availableUpdate, state.staleSince, state.lastSyncError),
                contentPadding = screenPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.selectedClassId == null) {
                    item {
                        InfoCard("Witaj w eLektronie",
                            "Nie wybrano jeszcze klasy. Przejdź do Ustawień i wybierz swoją klasę.")
                    }
                } else {
                    state.availableUpdate?.let { update ->
                        item(key = "update") {
                            UpdateBanner(
                                update = update,
                                onLater = { viewModel.dismissUpdate(update.versionName) }
                            )
                        }
                    }
                    state.staleSince?.let { since ->
                        item(key = "stale") { StaleNote(since) }
                    }
                    state.lastSyncError?.let { err ->
                        item(key = "error") {
                            if (IncompleteSchoolDataException.isWarning(err)) WarningNote(err)
                            else ErrorBanner(err, syncing = state.isSyncing) { viewModel.refresh() }
                        }
                    }

                    // Tylko gdy widoczny: pusty element listy dokładał odstęp (spacedBy) - zbędna przerwa
                    // nad "Następną lekcją".
                    if (state.isSyncing && !state.isRefreshing && state.lastSyncError == null) {
                        item(key = "syncing") { SyncingIndicator(Modifier.animateItem(placementSpec = null)) }
                    }

                    if (state.showNextLesson) {
                        val icon = when (state.nextLessonStatus) {
                            DashboardViewModel.LessonStatus.Now -> Icons.Filled.PlayArrow
                            DashboardViewModel.LessonStatus.Break -> Icons.Filled.FreeBreakfast
                            else -> Icons.Filled.Schedule
                        }
                        val title = when (state.nextLessonStatus) {
                            DashboardViewModel.LessonStatus.Now -> "Trwa teraz"
                            DashboardViewModel.LessonStatus.Break -> "Przerwa · następna lekcja"
                            DashboardViewModel.LessonStatus.Next ->
                                state.nextLessonDayLabel?.let { "Następna lekcja · $it" } ?: "Następna lekcja"
                            DashboardViewModel.LessonStatus.None -> "Następna lekcja"
                        }
                        item(key = "h_next") { SectionTitle(title, icon = icon) }
                        item(key = "next") {
                            // Dziś święto, przerwa albo ferie: bez tego strona główna pokazywała tylko "Następna lekcja · Jutro".
                            // Po dzisiejszych lekcjach także jutrzejszy dzień wolny ("Jutro wolne · Święto Niepodległości").
                            val today = AppClock.today()
                            val dayOff = remember(today, state.daysOff, state.nextLesson, state.nextLessonStatus) {
                                val calendar = SchoolCalendar
                                fun reason(day: LocalDate) = calendar.dayOff(day)
                                    ?: if (day in state.daysOff) "Lekcje ukryte przez Ciebie" else null
                                reason(today)?.let { "Dziś wolne · $it" }
                                    ?: reason(today.plusDays(1))?.takeIf { state.nextLesson?.date != today }?.let { "Jutro wolne · $it" }
                            }
                            if (dayOff != null && state.nextLessonStatus != DashboardViewModel.LessonStatus.Now) {
                                Text(dayOff, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                            }
                            if (state.loadingTimetable) DelayedLoading { LoadingCard("Ładowanie planu lekcji…") }
                            else {
                                NextLessonCard(state) { onOpenTimetable(state.nextLesson?.date) }
                                // Ustawienia → Strona główna → "Kolejna lekcja": co po niej (zwykła karta, nie w kolorze akcentu).
                                state.followingLesson?.let { next ->
                                    Spacer(Modifier.height(8.dp))
                                    FollowingLessonCard(next) { onOpenTimetable(next.date) }
                                }
                            }
                        }
                    }

                    // Do końca lekcji dzisiaj (Ustawienia -> Strona główna) - tylko gdy włączone i dziś są jeszcze lekcje.
                    state.dayEnd?.let { info -> item(key = "day_end") { DayEndCard(info) } }

                    // Jak wyżej: karta Przejazdów tylko wtedy, gdy ma się pojawić (inaczej pusty odstęp).
                    if (state.departureDirection != null && state.departureDirection == transitDirection.direction &&
                        transitSettings.ready && !transitSettings.failed && transitSettings.preferences.showOnDashboard) {
                        item(key = "departure") {
                            DashboardDeparture(transitViewModel, state.departureDirection, onOpenTransit)
                        }
                    }
                    if (state.showSubstitutions) {
                        item(key = "h_subs") {
                            val t = if (state.upcomingSubstitutions.isEmpty()) "Zastępstwa"
                                else "Zastępstwa (${state.upcomingSubstitutions.size})"
                            SectionTitle(t, icon = Icons.Filled.EventBusy)
                        }
                        when {
                            state.loadingSubs -> item(key = "subs_loading") { DelayedLoading { LoadingCard("Ładowanie zastępstw…") } }
                            state.upcomingSubstitutions.isEmpty() -> item(key = "subs_empty") { EmptyCard(if (state.substitutionsChecked) "Brak zastępstw" else "Brak potwierdzonych danych") }
                            else -> items(state.upcomingSubstitutions, key = { "sub_${it.id}" }) {
                                SubstitutionRow(it, onClick = onOpenSubstitutions)
                            }
                        }
                    }
                }

                // Informacja szkoły (np. zamiana sal) dla pokazywanego dnia - pierwsza w ogłoszeniach (Ustawienia ->
                // Strona główna). Dawniej osobna karta nad następną lekcją. Przy ukrytych ogłoszeniach zostaje sama.
                val notice = state.schoolNotice
                val anns = if (state.showAnnouncements) state.latestAnnouncements else emptyList()
                val annsLoading = state.showAnnouncements && anns.isEmpty() && state.loadingAnns
                if (notice != null || anns.isNotEmpty() || annsLoading) {
                    item(key = "h_anns") {
                        SectionTitle(if (state.showAnnouncements) "Najnowsze ogłoszenia" else "Informacje szkoły", icon = Icons.Filled.Campaign)
                    }
                    notice?.let { (day, n) ->
                        item(key = "school_notice") {
                            SchoolNoticeCard(n,
                                compact = true, modifier = Modifier.animateItem(placementSpec = null),
                                title = "Informacja szkoły · " + noticeDayLabel(day, AppClock.today()))
                        }
                    }
                    items(anns, key = { "ann_${it.id}" }) { ann ->
                        AnnouncementRow(ann, Modifier.animateItem(placementSpec = null)) { onOpenAnnouncement(ann.id) }
                    }
                    if (annsLoading) item(key = "anns_loading") { DelayedLoading { LoadingCard("Ładowanie ogłoszeń…") } }
                }
            }
        }
    }
}

/** Baner o nowej wersji aplikacji na GitHubie. */
@Composable
private fun UpdateBanner(update: AppUpdate, onLater: () -> Unit) {
    ElektronCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Dostępna nowa wersja ${update.versionName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(10.dp))
            // Pobieranie i instalacja w aplikacji (wersja z GitHuba), z paskiem postępu.
            UpdateActions(update, onLater, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** Subtelna informacja, z kiedy są dane — gdy ostatni udany sync był ponad godzinę temu. */
@Composable
private fun StaleNote(since: Instant) {
    val zoned = since.atZone(AppClock.schoolZone)
    val today = LocalDate.now(AppClock.schoolZone)
    val day = when (zoned.toLocalDate()) {
        today -> "dziś"
        today.minusDays(1) -> "wczoraj"
        else -> zoned.format(DateTimeFormatter.ofPattern("dd.MM"))
    }
    Text(
        "Dane z $day, ${zoned.format(DateTimeFormatter.ofPattern("HH:mm"))}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp)
    )
}

@Composable
private fun SyncingIndicator(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text("Synchronizacja…", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LoadingCard(text: String) {
    ElektronCard {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(text, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyCard(text: String) {
    ElektronCard {
        Text(text, Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorBanner(text: String, syncing: Boolean, onRetry: () -> Unit) {
    val onError = MaterialTheme.colorScheme.onErrorContainer
    ElektronCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = onError)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = onError)
        }
        // W trakcie synchronizacji (np. pierwszej po aktualizacji) karta zostaje na miejscu,
        // ale widać, że sprawdzanie trwa - bez wciskania "Spróbuj ponownie" w ciemno.
        // Przycisk w kolorach karty: tonalny przycisk w akcencie (np. zielonym) gryzł się z czerwienią.
        TextButton(onClick = onRetry, enabled = !syncing,
            colors = ButtonDefaults.textButtonColors(contentColor = onError, disabledContentColor = onError.copy(alpha = 0.6f)),
            // Napis przycisku pod tekstem komunikatu: 16 + 24 (ikona) + 12, a przycisk ma własne 12 dp z boku.
            modifier = Modifier.padding(start = 40.dp, bottom = 4.dp)) {
            Text(if (syncing) "Sprawdzam…" else "Spróbuj ponownie", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Ostrzeżenie o niepełnych danych szkoły - informacja, nie błąd (ponowienie nic nie zmieni). */
@Composable
private fun WarningNote(text: String) {
    ElektronCard {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NextLessonCard(state: DashboardViewModel.State, onClick: () -> Unit) {
    // Zwolniona tylko część grup: zajęcia pozostałych i podpis, kto nie ma lekcji.
    val release = state.nextLesson?.let(SubstitutionDisplay::groupRelease)
    val planned = release?.lesson ?: state.nextLesson
    val aliases = LocalPersonalization.current.teachers
    // Zastępstwo jednej z kilku grup: zajęcia z planu i podpis "Grupa 2: J. Nowak · s. 211".
    val groupChanges = planned?.let { SubstitutionDisplay.groupSubstitution(aliases.lesson(it)) }?.changes.orEmpty()
    val lesson = planned?.let(SubstitutionDisplay::groupSubstitution)?.lesson ?: planned
    val sub = lesson?.substitution?.let(aliases::substitution)
    val changed = sub != null || release != null || groupChanges.isNotEmpty()
    val container = if (changed) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.primaryContainer
    val onContainer = if (changed) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onPrimaryContainer
    ElektronCard(containerColor = container, modifier = Modifier.animateContentSize(), onClick = onClick) {
        Column(Modifier.padding(18.dp)) {
            if (lesson == null) {
                Text(if (SchoolCalendar.classFinished(state.className, AppClock.today())) SchoolCalendar.CLASS_FINISHED
                    else if (state.className == null && SchoolCalendar.schoolSoon(AppClock.today())) "Brak zapisanego planu" else "Brak nadchodzących lekcji", style = MaterialTheme.typography.bodyLarge,
                    color = onContainer)
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        val personal = LocalPersonalization.current
                        val subjectName = lesson.groups.mapNotNull { g -> personal.subjectName(g.subject) }
                            .distinct().joinToString(" / ").ifBlank { null }
                        if (sub != null) {
                            // Zastępstwo: na pierwszym planie lekcja (z uwag szkoły) albo nauczyciel zastępujący, potem nauczyciel i sala.
                            Text(SubstitutionDisplay.headline(sub), style = MaterialTheme.typography.headlineSmall,
                                color = onContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Text(listOfNotNull(DateTexts.hours(lesson.timeFrom, lesson.timeTo), SubstitutionDisplay.place(sub)).joinToString(" · "),
                                style = MaterialTheme.typography.bodyLarge, color = onContainer)
                            Text("Za: " + listOfNotNull(subjectName, TeacherNames.display(sub.originalTeacher)).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium, color = onContainer.copy(alpha = 0.8f))
                            SubstitutionDisplay.noteForScreen(sub)?.let {
                                Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                    color = onContainer)
                            }
                        } else {
                            Text(subjectName ?: "Lekcja", style = MaterialTheme.typography.headlineSmall,
                                color = onContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            // Sala jak wszędzie ("s. 105"); bez sali tylko godziny, nie "sala -".
                            val room = lesson.groups.mapNotNull { it.room }.distinct().joinToString(", ").ifBlank { null }
                            Text(listOfNotNull(DateTexts.hours(lesson.timeFrom, lesson.timeTo), room?.let(Rooms::label)).joinToString(" · "),
                                style = MaterialTheme.typography.bodyLarge, color = onContainer)
                            JointGroups.teachers(lesson, personal.teachers::teacher)?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium,
                                    color = onContainer.copy(alpha = 0.8f))
                            }
                        }
                        (groupChanges + listOfNotNull(release?.description)).forEach {
                            Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                color = onContainer)
                        }
                        // Godziny dnia skróconego z informacji szkoły - z dopiskiem, skąd się wzięły.
                        lesson.shortened?.let { s ->
                            Text(ShortenedLessons.label(s) +
                                    (if (s.timesChanged) " · zwykle ${DateTexts.hours(s.regularFrom, s.regularTo)}" else ""),
                                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = onContainer)
                        }
                        lesson.note?.takeIf { lesson.moved != null && sub == null }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = onContainer)
                        }
                    }
                    LessonNumberBadge(lesson.number, onContainer)
                }
                if (state.lessonProgress != null && state.minutesLeft != null) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.lessonProgress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = onContainer,
                        trackColor = onContainer.copy(alpha = 0.15f),
                        drawStopIndicator = {}
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (state.nextLessonStatus == DashboardViewModel.LessonStatus.Break) "Lekcja za ${state.minutesLeft} min"
                        else "Zostało ${state.minutesLeft} min",
                        style = MaterialTheme.typography.labelLarge, color = onContainer
                    )
                }
                state.countdownMinutes?.let { mins ->
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = onContainer.copy(alpha = 0.12f)
                    ) {
                        Text("Za $mins min",
                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge, color = onContainer)
                    }
                }
            }
        }
    }
}

/** "Do końca lekcji: 2 h 10 min", godzina końca i pasek całego dnia szkolnego. */
@Composable
private fun DayEndCard(info: SchoolDayEnd.Info) {
    val colors = MaterialTheme.colorScheme
    ElektronCard(modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "Do końca lekcji ${info.left}, koniec o ${info.end}"
    }) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Do końca lekcji", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    Text(info.left, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("koniec", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text("${info.end}", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { info.progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = colors.primary,
                trackColor = colors.primary.copy(alpha = 0.15f),
                drawStopIndicator = {}
            )
        }
    }
}

/** "Potem": kolejna lekcja w jednej linii nazwy i linii godziny z salą (druga przy dużych literach albo zmianie w grupie). */
@Composable
private fun FollowingLessonCard(lesson: Lesson, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val personal = LocalPersonalization.current
    val release = SubstitutionDisplay.groupRelease(lesson)
    val planned = release?.lesson ?: lesson
    val groupChanges = SubstitutionDisplay.groupSubstitution(personal.teachers.lesson(planned))?.changes.orEmpty()
    val shown = SubstitutionDisplay.groupSubstitution(planned)?.lesson ?: planned
    val sub = shown.substitution?.let(personal.teachers::substitution)
    val subject = shown.groups.mapNotNull { g -> personal.subjectName(g.subject) }.distinct().joinToString(" / ").ifBlank { null }
    val title = if (sub != null) SubstitutionDisplay.headline(sub) else subject ?: "Lekcja"
    val place = if (sub != null) SubstitutionDisplay.place(sub)
        else shown.groups.mapNotNull { it.room }.distinct().joinToString(", ").ifBlank { null }?.let(Rooms::label)
    val details = (listOfNotNull(DateTexts.hours(lesson.timeFrom, lesson.timeTo), place, if (sub != null) "zastępstwo" else null) + groupChanges +
        listOfNotNull(release?.label)).joinToString(" · ")
    ElektronCard(onClick = onClick, modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "Potem: ${lesson.number}. lekcja, $title, $details"
    }) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Potem", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            LessonNumberBadge(lesson.number, colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LessonNumberBadge(number: Int, color: Color) {
    Surface(shape = RoundedCornerShape(12.dp), color = color.copy(alpha = 0.12f)) {
        Text("$number", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun SubstitutionRow(
    s: Substitution,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    ElektronCard(modifier = Modifier.semantics(mergeDescendants = true) {}.then(modifier), onClick = onClick) {
        SubstitutionContent(s, showDate = true)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    ElektronCard {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AnnouncementRow(a: Announcement, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fmt = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val date = a.publishedAt.atZone(AppClock.schoolZone).toLocalDate().format(fmt)
    ElektronCard(modifier = modifier, onClick = onClick) {
        remember(a.coverImageUrl) { SafeUrls.schoolImage(a.coverImageUrl) }?.let { url ->
            val context = LocalContext.current
            // Pełna szerokość, proporcje 16:9, przycięcie — dawniej ContentScale.Fit
            // zostawiał puste pasy po bokach obrazka.
            // Łagodne pojawienie się obrazka + tło zamiast pustego miejsca podczas wczytywania.
            AsyncImage(
                model = remember(context, url) { ImageRequest.Builder(context).data(url).crossfade(250).build() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.cardImage().fillMaxWidth().aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            )
        }
        Column(Modifier.padding(16.dp)) {
            Text(date, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(a.title, style = MaterialTheme.typography.titleMedium, maxLines = 3,
                overflow = TextOverflow.Ellipsis)
            a.excerpt?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "dziś", "jutro" albo nazwa dnia - dzień informacji szkoły na stronie głównej. */
internal fun noticeDayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "dziś"
    today.plusDays(1) -> "jutro"
    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pl-PL"))
}
