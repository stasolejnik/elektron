package pl.zse.bydgoszcz.elektron.presentation.timetable

import androidx.compose.foundation.text.TextAutoSize
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import pl.zse.bydgoszcz.elektron.presentation.common.tourTarget
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
// Int * Dp (minuty * wysokość minuty) - operator rozszerzający, wymaga importu.
import androidx.compose.ui.unit.times
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.floor
import kotlin.math.max
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalDockInset
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassRim
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/** Przy dużej czcionce rośnie też liczba wierszy potrzebna na nazwę w wąskiej kolumnie. */
private fun minuteHeight(scale: Float): Dp = (1.15f * (1f + 2f * (scale.coerceIn(1f, 2f) - 1f))).dp
private val TIME_COLUMN: Dp = 38.dp
/** Największe i najmniejsze litery w kafelku. */
private const val TILE_TEXT = 12f
private const val SMALLEST_TILE_TEXT = 9f
private val DAY_SHORT = mapOf(
    DayOfWeek.MONDAY to "pon", DayOfWeek.TUESDAY to "wt", DayOfWeek.WEDNESDAY to "śr",
    DayOfWeek.THURSDAY to "czw", DayOfWeek.FRIDAY to "pt"
)
private val MONTH_SHORT = listOf("STY", "LUT", "MAR", "KWI", "MAJ", "CZE", "LIP", "SIE", "WRZ", "PAŹ", "LIS", "GRU")

/**
 * Plan tygodnia w układzie siatki (jak w eduVulcan): po lewej godziny, 5 kolumn dni, lekcje
 * rozmieszczone według godzin (okienka i przerwy widać jako puste miejsca). W kafelku tylko
 * nazwa przedmiotu - szczegóły po dotknięciu ([onLessonClick]). Przewijana w pionie.
 */
@Composable
internal fun WeekGrid(
    week: List<TimetableViewModel.DayColumn>,
    modifier: Modifier = Modifier,
    notes: Map<String, LessonNote>,
    onNote: (Lesson) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    focusedDay: LocalDate? = null,
    openingId: Int? = null,
    /** false - siatka cudzego planu (nauczyciel, sala): bez notatek i bez celu przewodnika. */
    ownPlan: Boolean = true,
    now: LocalDateTime = rememberNow().value
) {
    val days = remember(week) { week.filter { it.dayOfWeek in DAY_SHORT.keys }.sortedBy { it.date } }
    val today = now.toLocalDate()
    val selectedDay = WeekOpening.selectedDay(days.map { it.date }, focusedDay, today)
    val all = remember(days) { days.flatMap { it.lessons } }
    // Zakres godzin siatki: od pełnej godziny przed pierwszą lekcją do pełnej godziny po ostatniej.
    val startMin = (all.minOfOrNull { it.timeFrom.hour } ?: 8) * 60
    val endMin = ((all.maxOfOrNull { it.timeTo.toSecondOfDay() / 60 } ?: (15 * 60)) + 59) / 60 * 60
    val totalMin = max(endMin - startMin, 60)
    val density = LocalDensity.current
    val perMinute = minuteHeight(density.fontScale)
    // Ustaw przewinięcie przed pierwszym rysowaniem. Zmiana minuty nie przesuwa czytanej siatki.
    val scroll = key(days.firstOrNull()?.date, selectedDay, openingId, startMin, endMin, perMinute) {
        val initial = remember {
            val minute = WeekOpening.startMinute(selectedDay, all, now) ?: startMin
            with(density) { ((minute - startMin) * perMinute - 90.dp).roundToPx().coerceAtLeast(0) }
        }
        rememberScrollState(initial)
    }

    Column(modifier) {
        WeekHeader(days, today)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Margines pod siatką - ostatnią lekcję da się przewinąć nad pasek nawigacji.
        Row(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom = 24.dp + LocalDockInset.current)) {
            TimeColumn(startMin, endMin, perMinute)
            days.forEach { day ->
                DayGridColumn(
                    day = day, startMin = startMin, totalMin = totalMin, perMinute = perMinute,
                    nowMinute = if (day.date == today) now.toLocalTime().toSecondOfDay() / 60 else null,
                    nowTime = now.toLocalTime(),
                    onLessonClick = onLessonClick,
                    notes = notes, onNote = onNote, ownPlan = ownPlan,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WeekHeader(days: List<TimetableViewModel.DayColumn>, today: LocalDate) {
    val labelSize = remember { TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 12.sp) }
    val weekdaySize = remember { TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 15.sp) }
    val daySize = remember { TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 17.sp) }
    val months = remember(days) { days.map { it.date.monthValue }.distinct() }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            months.joinToString("/\n") { MONTH_SHORT[it - 1] },
            modifier = Modifier.width(TIME_COLUMN),
            style = MaterialTheme.typography.labelSmall,
            autoSize = labelSize,
            maxLines = months.size.coerceAtLeast(1),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        days.forEach { day ->
            // Kółko tylko przy dzisiejszym dniu - w innym tygodniu żaden dzień nie jest wyróżniony
            // (dawniej kółko dostawał dzień wybrany do przewinięcia, np. środa następnego tygodnia).
            val isToday = day.date == today
            // Dzień wolny (święto, ferie): nagłówek przygaszony jak lekcje w kolumnie.
            val off = SchoolCalendar.isDayOff(day.date) || day.lessons.any { it.personalDayOff || SchoolCalendar.classFinished(it.className, day.date) }
            val labelColor = if (off) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(DAY_SHORT[day.dayOfWeek].orEmpty(), style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, autoSize = weekdaySize, color = labelColor)
                Box(
                    Modifier.padding(top = 2.dp).size(32.dp).clip(CircleShape)
                        .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${day.date.dayOfMonth}",
                        maxLines = 1,
                        autoSize = daySize,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else labelColor
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeColumn(startMin: Int, endMin: Int, perMinute: Dp) {
    val hourSize = remember { TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.sp) }
    Box(Modifier.width(TIME_COLUMN).height((endMin - startMin) * perMinute)) {
        for (hourMin in startMin until endMin step 60) {
            Text(
                "%02d:00".format(hourMin / 60),
                modifier = Modifier.offset(y = ((hourMin - startMin) * perMinute + 2.dp)).fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                autoSize = hourSize,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DayGridColumn(
    day: TimetableViewModel.DayColumn,
    startMin: Int,
    totalMin: Int,
    perMinute: Dp,
    nowMinute: Int?,
    nowTime: LocalTime,
    onLessonClick: (Lesson) -> Unit,
    notes: Map<String, LessonNote>, onNote: (Lesson) -> Unit,
    ownPlan: Boolean = true,
    modifier: Modifier
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val nowColor = MaterialTheme.colorScheme.primary
    // Dzisiejsza kolumna - delikatne tło w kolorze akcentu.
    val todayTint = if (nowMinute != null) nowColor.copy(alpha = 0.06f) else Color.Transparent
    // Dzień wolny: zwykły plan ze strony szkoły przygaszony, bez trwającej lekcji.
    val off = SchoolCalendar.isDayOff(day.date) || day.lessons.any { it.personalDayOff || SchoolCalendar.classFinished(it.className, day.date) }
    Box(
        modifier.height(totalMin * perMinute).background(todayTint).drawBehind {
            // Pionowa linia kolumny i poziome linie pełnych godzin.
            drawLine(lineColor, Offset(0f, 0f), Offset(0f, size.height), 1f)
            var m = 0
            while (m <= totalMin) {
                val y = (m * perMinute).toPx()
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
                m += 60
            }
        }
    ) {
        day.lessons.forEach { lesson ->
            val from = (lesson.timeFrom.toSecondOfDay() / 60 - startMin).coerceAtLeast(0)
            // Błędne godziny na stronie szkoły (koniec przed początkiem) dawałyby ujemną wysokość
            // kafelka - wyjątek w Compose i zamknięcie aplikacji. Najmniej 15 min.
            val length = ((lesson.timeTo.toSecondOfDay() - lesson.timeFrom.toSecondOfDay()) / 60).coerceAtLeast(15)
            LessonTile(
                lesson = lesson,
                lengthMin = length,
                state = when {
                    off -> "dzień wolny"
                    lesson.shortened?.suspended == true -> "zajęcia zawieszone"
                    else -> null
                },
                ongoing = !off && nowMinute != null && LessonClock.isOngoing(lesson, nowTime),
                modifier = Modifier.offset(y = from * perMinute).height(length * perMinute).fillMaxWidth()
                    .then(if (off || lesson.hidden || lesson.shortened?.suspended == true) Modifier.graphicsLayer { alpha = 0.65f } else Modifier)
                    .then(if (ownPlan && !off && lesson == day.lessons.first()) Modifier.tourTarget("plan:lesson") else Modifier),
                hasNote = notes.containsKey(LessonNote.key(lesson)),
                onLongClick = if (ownPlan && (LessonNote.canEdit(lesson, AppClock.now()) || notes.containsKey(LessonNote.key(lesson)))) ({ onNote(lesson) }) else null,
                onClick = { onLessonClick(lesson) }
            )
        }
        // Linia aktualnej godziny (dzisiejsza kolumna).
        if (nowMinute != null && nowMinute in startMin..(startMin + totalMin)) {
            Box(
                Modifier.offset(y = (nowMinute - startMin) * perMinute - 1.dp).fillMaxWidth().height(2.dp)
                    .background(nowColor)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LessonTile(lesson: Lesson, lengthMin: Int, ongoing: Boolean, modifier: Modifier, hasNote: Boolean, onLongClick: (() -> Unit)?,
    /** Dlaczego kafelek jest przygaszony - na ekranie widać to z nagłówka dnia, czytnik ekranu potrzebuje słów. */
    state: String? = null, onClick: () -> Unit) {
    // Ile linii nazwy mieści kafelek (14 sp na linię, 6 dp marginesów) - wielokropek działa
    // tylko z limitem linii, a nie z ograniczoną wysokością.
    val fontScale = LocalDensity.current.fontScale   // większa czcionka systemowa = wyższe linie
    val personal = LocalPersonalization.current
    // Zwolniona tylko część grup: przedmiot pozostałych i podpis, kto nie ma lekcji.
    val release = SubstitutionDisplay.groupRelease(lesson)
    val shown = release?.lesson ?: lesson
    val sub = shown.substitution?.let(personal.teachers::substitution)
    val changed = sub != null || release != null || lesson.moved != null
    val names = shown.groups.mapNotNull { personal.subjectName(it.subject) }.distinct()
    // Zastępstwo jednej z kilku grup: przedmiot tej grupy (nie pierwszej z lekcji) i jej numer.
    val group = SubstitutionDisplay.changedGroup(shown)
    val name = sub?.let { personal.subjectName(LessonGroups.subjectFor(it, shown.groups)) } ?: names.firstOrNull() ?: lesson.note ?: "Lekcja"
    val others = SubstitutionDisplay.otherGroups(shown).map { SubstitutionDisplay.groupChange(personal.teachers.substitution(it)) }
    val more = (names.size - 1).takeIf { it > 0 }
    val scheme = MaterialTheme.colorScheme
    val subjectColor: Color? = personal.subjectColor(shown.groups.firstOrNull()?.subject)
    // Bez rozpakowywania Triple<Color>: Color ma własne component1..4 (kanały koloru).
    // Kolor akcentu (Ustawienia -> Wygląd): delikatny odcień tła i pasek (dawniej szary).
    val bg: Color = when {
        changed -> scheme.tertiaryContainer
        ongoing -> scheme.primaryContainer
        else -> lerp(scheme.surfaceContainerHigh, scheme.primary, 0.10f)
    }
    val fg: Color = when {
        changed -> scheme.onTertiaryContainer
        ongoing -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    val bar: Color = when {
        changed -> scheme.tertiary
        else -> subjectColor ?: scheme.primary
    }
    val description = buildString {
        append("${lesson.number}. lekcja, ${DateTexts.hours(lesson.timeFrom, lesson.timeTo)}, ")
        append(names.joinToString(" / ").ifBlank { name })
        state?.let { append(", $it") }
        if (lesson.hidden) append(", ukryta")
        if (hasNote) append(", zapisana notatka")
        if (sub != null) append(", zastępstwo${group?.let { ", grupa $it" }.orEmpty()}: ${SubstitutionDisplay.headline(sub)}")
        others.forEach { append(", $it") }
        release?.let { append(", ${it.label}") }
        if (lesson.moved != null && sub == null) append(", ${lesson.note}")
    }
    // W motywie "Szkło" kafelek ma większe zaokrąglenia i cienką, jasną krawędź, jak karty.
    val shape = RoundedCornerShape(if (LocalGlass.current == null) 6.dp else 10.dp)
    Row(
        modifier.padding(horizontal = 2.dp, vertical = 1.dp).clip(shape).background(bg).glassRim(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Dodaj lub edytuj notatkę").semantics(mergeDescendants = true) { contentDescription = description }
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(bar))
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp)) {
            // Zastępstwo: zamiast samej strzałki - przedmiot i co się dzieje (zastępca albo informacja
            // szkoły) z salą.
            val change = if (sub != null) {
                val headline = SubstitutionDisplay.headline(sub)
                // Lekcja z uwag ("edukacja zdrowotna") zastępuje przedmiot z planu - jak w widoku dnia; inaczej przedmiot i zmiana.
                val groupText = group?.let { "gr. $it" }
                if (SubstitutionDisplay.lesson(sub) != null) listOfNotNull(headline, groupText, SubstitutionDisplay.place(sub)).joinToString(" · ")
                else listOfNotNull(name, groupText, headline, SubstitutionDisplay.place(sub)).joinToString(" · ")
            } else name
            val tileText = (listOfNotNull(change, release?.label) + others).joinToString(" · ")
            // Pierwsza nazwa w kafelku: lekcja z zastępstwa albo przedmiot z planu. Dalsze nazwiska mogą się dzielić i uciąć.
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.bodySmall
            val lead = sub?.let(SubstitutionDisplay::lesson) ?: name
            val rest = tileText.removePrefix(lead)
            val width = constraints.maxWidth
            val shownName = remember(lead, width, style, fontScale) { measurer.tileName(lead, style, width) }
            val fontSize = shownName.size
            val height = lengthMin * minuteHeight(fontScale).value
            val lines = ((height - 6f) / ((fontSize + 2f) * fontScale)).toInt().coerceAtLeast(1)
            // Notatka (✎) i kolejne grupy (+1) w prawym dolnym rogu, nie przed nazwą: "✎ matematyka" w wąskiej
            // kolumnie nie mieściło się nawet przy 9 sp i dzieliło się na "✎ matematy-ka". Nazwa ma wtedy linię mniej.
            val corner = listOfNotNull(if (hasNote) "✎" else null, more?.let { "+$it" }).joinToString(" ").ifEmpty { null }
            Text(
                if (rest.length < tileText.length) shownName.text + breakableName(rest) else breakableName(tileText),
                color = fg,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 2f).sp,
                maxLines = if (corner != null) (lines - 1).coerceAtLeast(1) else lines,
                overflow = TextOverflow.Ellipsis,
                style = style.copy(
                    // Dzielenie wyrazów ("Infor-matyka") zamiast ucinania w połowie słowa. Nazwa, której słowa mieszczą się
                    // w całości, nie potrzebuje go - inaczej "zaj wojskowe" dzieliło się na "zaj wojsko-we".
                    hyphens = if (rest.isEmpty() && shownName.whole) Hyphens.None else Hyphens.Auto,
                    lineBreak = LineBreak.Paragraph
                )
            )
            if (corner != null) {
                Text(corner, color = fg, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

private const val ZERO_WIDTH_SPACE = '\u200B'
private val ABBREVIATION_END = Regex("(?<=\\p{L}{3}[._])(?=\\p{L}{2})|(?<=\\p{Ll}{2})(?=\\p{Lu}\\p{Ll})")
private val SHORT_BEGINNING = Regex("(?<=(?<!\\p{L})\\p{L}{1,2}[._])(?=\\p{L}{3})")

/**
 * Nazwy bez spacji ze strony szkoły ("Zaj.Prakt_ElUP", "PracTechKomp") mogą przejść do nowej linii po kropce, podkreśleniu
 * albo przed wielką literą - inaczej w wąskiej kolumnie dzieliły się w środku słowa. Krótkie początki ("j.polski",
 * "e_zdrowotna") zostają razem; [afterShort] przenosi to, co po nich, do nowej linii.
 */
internal fun breakableName(name: String, afterShort: Boolean = false): String =
    name.replace(ABBREVIATION_END, ZERO_WIDTH_SPACE.toString()).let { if (afterShort) it.replace(SHORT_BEGINNING, "\n") else it }

/** Nazwa w kafelku: zapis z miejscami na nową linię, wielkość liter (sp) i czy żadne słowo nie dzieli się w środku. */
private class TileName(val text: String, val size: Float, val whole: Boolean)

/** Największe litery, przy których słowa są w całości; gdy "r_matematyka" jest za długa nawet najmniejszymi, "r_" ma osobną linię. */
private fun TextMeasurer.tileName(name: String, style: TextStyle, width: Int): TileName {
    val texts = listOf(breakableName(name), breakableName(name, afterShort = true))
    texts.forEach { text ->
        val words = text.split(' ', '/', '\n', ZERO_WIDTH_SPACE).filter { it.isNotBlank() }
        fun widest(size: Float) = words.maxOfOrNull { measure(it, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width } ?: 0
        val full = widest(TILE_TEXT)
        // Szerokość napisu nie maleje dokładnie razem z literami, więc wyliczoną wielkość trzeba jeszcze zmierzyć.
        val size = if (full <= width) TILE_TEXT else generateSequence(floor(TILE_TEXT * width / full * 4) / 4) { it - 0.25f }
            .takeWhile { it >= SMALLEST_TILE_TEXT }.firstOrNull { widest(it) <= width }
        if (size != null) return TileName(text, size, whole = true)
    }
    return TileName(texts.last(), SMALLEST_TILE_TEXT, whole = false)
}
