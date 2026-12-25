package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import pl.zse.bydgoszcz.elektron.presentation.common.PagingButton
import androidx.compose.runtime.mutableStateOf
import pl.zse.bydgoszcz.elektron.presentation.common.tourTarget
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import java.time.LocalDateTime
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import androidx.compose.foundation.rememberScrollState
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder
import pl.zse.bydgoszcz.elektron.presentation.common.rememberMessageListState
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTopInset

// Strony planu: dzień (lista lekcji, dzień wolny, skrócone lekcje) i tydzień (siatka) oraz karty komunikatów.

@Composable
internal fun DayPage(
    date: LocalDate,
    personalDayOff: Boolean,
    week: List<TimetableViewModel.DayColumn>?,
    clock: LocalDateTime,
    loading: Boolean,
    pastWeek: Boolean,
    modifier: Modifier,
    notes: Map<String, LessonNote>,
    onNote: (Lesson) -> Unit,
    onLessonClick: (Lesson) -> Unit
) {
    val lessons = week?.firstOrNull { it.date == date }?.lessons.orEmpty()
    val dayOff = if (personalDayOff) listOfNotNull("To Twój dzień wolny.", hint("Dotknij przekreślonego oka, żeby przywrócić lekcje.")).joinToString(" ")
        else if (SchoolCalendar.classFinished(lessons.firstOrNull()?.className, date)) SchoolCalendar.CLASS_FINISHED
        else SchoolCalendar.dayOff(date).takeIf { SchoolCalendar.enabled }
    var showPlan by rememberSaveable(date, dayOff) { mutableStateOf(false) }
    // Skrócone lekcje / zawieszone zajęcia z informacji szkoły: jedno wyjaśnienie nad lekcjami.
    val shortened = if (dayOff == null) ShortenedLessons.dayHeader(lessons) else null
    LazyColumn(
        modifier,
        state = rememberMessageListState(shortened),
        contentPadding = screenPadding(horizontal = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Podgląd nie zmienia ustawień dnia ani przypomnień.
        if (dayOff != null && (personalDayOff || lessons.isNotEmpty())) {
            item(key = "day_off") {
                DayOffCard(dayOff, showPlan, if (lessons.isEmpty()) null else ({ showPlan = !showPlan }))
            }
            if (!showPlan || lessons.isEmpty()) return@LazyColumn
        }
        if (lessons.isEmpty()) {
            // Plan tygodnia jest w bazie, a ten dzień po prostu nie ma lekcji — to nie ładowanie.
            val weekHasLessons = week?.any { it.lessons.isNotEmpty() } == true
            item { if (weekHasLessons) NoLessonsCard() else EmptyOrLoading(loading, pastWeek) }
        } else {
            shortened?.let { (title, text) ->
                item(key = "shortened") { ShortenedDayCard(title, text) }
            }
            val isToday = date == clock.toLocalDate() && dayOff == null
            // Ta sama reguła co strona główna i widżety (LessonClock): "Za X min" tylko przy
            // następnej lekcji w przerwie albo w ostatnich 30 min przed nią. Dawniej każda
            // następna lekcja po wcześniejszej dostawała odliczanie - w trakcie lekcji 3. przy
            // lekcji 4. widniało np. "Za 52 min".
            val status = if (isToday) LessonClock.status(lessons, clock) else null
            items(lessons, key = { it.id }) { lesson ->
                if (lesson.hidden) {
                    HiddenLessonRow(lesson.number) { onLessonClick(lesson) }
                    return@items
                }
                val badge = when (status) {
                    is LessonClock.During -> if (status.lesson.id == lesson.id) "Trwa teraz" else null
                    is LessonClock.Break -> if (status.next.id == lesson.id) "Za ${status.minutesUntil} min" else null
                    is LessonClock.Before -> if (status.next.id == lesson.id) status.minutesUntil?.let { "Za $it min" } else null
                    else -> null
                }
                LessonRow(lesson, badge, now = if (isToday) clock.toLocalTime() else null, userNote = notes[LessonNote.key(lesson)],
                    modifier = (if (dayOff != null || lesson.shortened?.suspended == true) Modifier.graphicsLayer { alpha = 0.65f } else Modifier)
                        .then(if (lesson == lessons.first()) Modifier.tourTarget("plan:lesson") else Modifier),
                    onLongClick = if (LessonNote.canEdit(lesson, clock) || notes.containsKey(LessonNote.key(lesson))) ({ onNote(lesson) }) else null,
                    onClick = { onLessonClick(lesson) })
            }
        }
    }
}

@Composable
private fun HiddenLessonRow(number: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLow, contentColor = colors.onSurfaceVariant, border = glassBorder()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(20.dp))
            Text("$number. lekcja ukryta", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ChevronRight, "Szczegóły lekcji", Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun WeekPage(
    week: List<TimetableViewModel.DayColumn>?,
    clock: LocalDateTime,
    loading: Boolean,
    pastWeek: Boolean,
    modifier: Modifier,
    notes: Map<String, LessonNote>,
    onNote: (Lesson) -> Unit,
    focusedDay: LocalDate,
    openingId: Int?,
    onLessonClick: (Lesson) -> Unit
) {
    if (week == null || week.all { it.lessons.isEmpty() }) {
        // Przewijalne jak lista w widoku dnia: ruch na krawędzi przełącza tydzień (edgePaging).
        // Dawniej z pustego albo wczytywanego tygodnia nie dało się wyjść gestem.
        Box(modifier.verticalScroll(rememberScrollState()).padding(screenPadding(horizontal = 12.dp, top = 12.dp, bottom = 12.dp))) { EmptyOrLoading(loading, pastWeek) }
        return
    }
    // Siatka jak w eduVulcan: godziny po lewej, 5 dni, same nazwy przedmiotów.
    WeekGrid(week, modifier.padding(top = LocalTopInset.current), notes, onNote, onLessonClick, focusedDay, openingId, now = clock)
}

/** Dzień bez zajęć mimo planu: powód, a zwykły plan tygodnia ze strony szkoły dopiero po dotknięciu. */
@Composable
internal fun DayOffCard(reason: String, showPlan: Boolean, onTogglePlan: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, border = glassBorder()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Outlined.EventAvailable, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
            Text("Dzień wolny", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() })
            Text(reason, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (onTogglePlan != null) Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
                PagingButton(if (showPlan) "Ukryj zwykły plan" else "Pokaż zwykły plan",
                    earlier = showPlan, onClick = onTogglePlan)
            }
        }
    }
}

/** Dzień ze zmianą z informacji szkoły (skrócone lekcje, zawieszone zajęcia) - nad lekcjami, w kolorze zmian. */
@Composable
private fun ShortenedDayCard(title: String, text: String) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer), border = glassBorder()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.semantics { heading() })
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun NoLessonsCard() {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, border = glassBorder()) {
        Text("Brak lekcji w tym dniu",
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyOrLoading(loading: Boolean, pastWeek: Boolean) {
    // Ładowanie: karta z kółkiem dopiero po chwili - plan z bazy przychodzi zwykle od razu,
    // a natychmiastowa karta "Ładuję plan…" tylko migała przed lekcjami.
    if (loading) {
        DelayedLoading { MessageCard(loading = true, text = "Ładuję plan…") }
    } else if (pastWeek) {
        // Miniony tydzień, którego nie ma w bazie: strona szkoły publikuje tylko aktualny plan,
        // więc odświeżanie nic tu nie da (dawniej wpisywało bieżący plan jako plan sprzed tygodni).
        MessageCard(loading = false, text = "Brak planu z tego tygodnia.",
            hint = hint("Strona szkoły publikuje tylko aktualny plan. eLektron pamięta minione tygodnie " +
                "(do 8 wstecz) tylko wtedy, gdy zdążył je wcześniej zapisać."))
    } else {
        MessageCard(loading = false, text = "Brak zapisanego planu na ten okres.",
            hint = hint("Odśwież przyciskiem u góry, gdy będzie internet."))
    }
}

@Composable
private fun MessageCard(loading: Boolean, text: String, hint: String? = null) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, border = glassBorder()) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (loading) CircularProgressIndicator()
            Text(text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hint != null) {
                Text(hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
