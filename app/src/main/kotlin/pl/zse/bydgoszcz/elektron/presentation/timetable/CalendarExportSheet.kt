package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSheet
import pl.zse.bydgoszcz.elektron.presentation.common.hint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import android.net.Uri
import java.io.File
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.domain.model.CalendarExport
import pl.zse.bydgoszcz.elektron.domain.model.ClassNames
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTonalButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronRadio

/**
 * Eksport planu do kalendarza: zakres, przypomnienie i plik .ics - otwarcie w aplikacji kalendarza,
 * udostępnienie albo zapis. Same lekcje z planu (z grupami użytkownika), bez zastępstw i notatek.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarExportSheet(
    load: suspend () -> Map<CalendarExport.Range, TimetableViewModel.CalendarLessons>,
    styles: Map<String, SubjectStyle>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by rememberSaveable { mutableStateOf(CalendarExport.Range.FOUR_WEEKS) }
    var reminder by rememberSaveable { mutableStateOf<Int?>(null) }
    var loaded by remember { mutableStateOf<Map<CalendarExport.Range, TimetableViewModel.CalendarLessons>?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<Uri?>(null) }
    val files = remember(context) { lazy { CalendarFiles(context.cacheDir) } }
    val busy = working || pending != null
    LaunchedEffect(retry) {
        failed = false
        loaded = runCatchingCancellable { load() }.onFailure { failed = true }.getOrNull()
    }
    val current = loaded?.get(range)

    suspend fun file(): Pair<String, String>? {
        val data = current ?: return null
        val minutes = reminder
        val events = withContext(Dispatchers.Default) { CalendarExport.events(data.lessons, styles) }
        val short = data.className?.let(ClassNames::shortName)?.takeIf { it.isNotBlank() }
        val name = "Plan lekcji" + (short?.let { " $it" } ?: "")
        val content = withContext(Dispatchers.Default) {
            CalendarExport.ics(events, name, Instant.ofEpochMilli(AppClock.millis()), minutes)
        }
        val fileName = "plan-lekcji" + (short?.filter { it.isLetterOrDigit() }?.let { "-$it" } ?: "") + ".ics"
        return fileName to content
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri != null) destination = uri
        else {
            val name = pending
            pending = null
            if (name != null) scope.launch(Dispatchers.IO) { files.value.pending(name).delete() }
        }
    }
    LaunchedEffect(destination) {
        val uri = destination ?: return@LaunchedEffect
        val name = pending ?: return@LaunchedEffect
        message = runCatchingCancellable {
            withContext(Dispatchers.IO) {
                val source = files.value.pending(name)
                source.inputStream().use { input ->
                    context.contentResolver.openOutputStream(uri, "wt")?.use { output -> input.copyTo(output) }
                        ?: error("brak dostępu do pliku")
                }
            }
            "Zapisano plik .ics."
        }.getOrElse { "Nie udało się zapisać pliku. Spróbuj ponownie." }
        pending = null
        destination = null
        withContext(Dispatchers.IO) { files.value.pending(name).delete() }
    }

    fun withFile(action: (File, String) -> Unit) {
        if (working || pending != null) return
        working = true
        message = null
        scope.launch {
            try {
                runCatchingCancellable {
                    val (name, content) = file() ?: error("brak planu")
                    val source = withContext(Dispatchers.IO) { files.value.prepare(content) }
                    action(source, name)
                }.onFailure {
                    pending = null
                    message = "Nie udało się przygotować pliku. Spróbuj ponownie."
                }
            } finally { working = false }
        }
    }

    fun shareUri(source: File, name: String) = FileProvider.getUriForFile(
        context, CalendarFileProvider.authority(context.packageName), source, name
    )

    val writing = working || destination != null
    val confirm = rememberNoteSheetConfirmation(false, writing) {}
    ElektronSheet(onDismissRequest = { if (!writing) onDismiss() }, sheetState = rememberExpandedSheetState(confirm)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CalendarOptions(loaded, range, reminder, busy, failed, message,
                onRange = { range = it; message = null },
                onReminder = { reminder = it; message = null },
                onRetry = { retry++ },
                onOpen = {
                    withFile { source, name ->
                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(shareUri(source, name), "text/calendar")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(view)
                        } catch (_: ActivityNotFoundException) {
                            message = "Brak aplikacji do otwierania plików .ics. Zapisz plik i zaimportuj go na komputerze."
                        }
                    }
                },
                onShare = {
                    withFile { source, name ->
                        val uri = shareUri(source, name)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/calendar"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, name)
                            clipData = ClipData.newRawUri(name, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Udostępnij plan w kalendarzu"))
                    }
                },
                onSave = {
                    withFile { source, name ->
                        pending = source.name
                        saver.launch(name)
                    }
                }
            )
        }
    }
}

@Composable
internal fun CalendarOptions(
    loaded: Map<CalendarExport.Range, TimetableViewModel.CalendarLessons>?,
    range: CalendarExport.Range, reminder: Int?, busy: Boolean, failed: Boolean, message: String?,
    onRange: (CalendarExport.Range) -> Unit, onReminder: (Int?) -> Unit,
    onRetry: () -> Unit, onOpen: () -> Unit, onShare: () -> Unit, onSave: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val current = loaded?.get(range)
    val short = current?.className?.let(ClassNames::shortName)
    Text("Eksport do kalendarza", style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() })
    Text((short?.let { "Klasa $it · " } ?: "") + "Twój plan bez zastępstw i notatek",
        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    if (failed || (loaded?.isEmpty() == true && !busy)) {
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text(if (failed) "Nie udało się wczytać planu." else "Brak zapisanego planu.")
        CalendarButton("Spróbuj ponownie", Icons.Outlined.Refresh, !busy, Modifier.fillMaxWidth(), onRetry)
        return
    }
    SectionLabel("Zakres")
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh, border = glassBorder()) {
        Column(Modifier.selectableGroup()) {
            CalendarExport.Range.entries.forEachIndexed { index, r ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.outlineVariant)
                val data = loaded?.get(r)
                RangeRow(
                    title = when (r) {
                        CalendarExport.Range.WEEK -> "Do końca tygodnia"
                        CalendarExport.Range.FOUR_WEEKS -> "4 tygodnie"
                        CalendarExport.Range.SCHOOL_YEAR -> "Do końca roku szkolnego"
                    },
                    detail = if (data == null) "Liczę lekcje…" else "${period(data.from, data.to)} · ${lessons(data.lessons.size)}",
                    selected = range == r, enabled = !busy, onClick = { onRange(r) }
                )
            }
        }
    }
    SectionLabel("Przypomnienie przed lekcją")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth / LocalDensity.current.fontScale < 280.dp) 2 else 4
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(null, 5, 10, 15).chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { minutes ->
                        val active = reminder == minutes
                        Surface(selected = active, onClick = { onReminder(minutes) }, enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 40.dp).semantics { role = Role.RadioButton },
                            shape = MaterialTheme.shapes.medium,
                            color = if (active) colors.primary else colors.surfaceContainerHigh,
                            contentColor = if (active) colors.onPrimary else colors.onSurface,
                            border = if (active) null else glassBorder()) {
                            Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                                Text(minutes?.let { "$it min" } ?: "Bez", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
    // O dalszych tygodniach także po wyłączeniu podpowiedzi: bez tego kalendarz pokazywałby po zmianie planu stare lekcje bez ostrzeżenia.
    listOfNotNull(hint("Pomijamy dni wolne i ukryte lekcje."), if (range == CalendarExport.Range.WEEK) null else
        "Dalsze tygodnie powtarzają ostatni znany plan. Po zmianie planu zaimportuj plik ponownie.").takeIf { it.isNotEmpty() }?.let {
        Text(it.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    val ready = !busy && !current?.lessons.isNullOrEmpty()
    ElektronButton(onClick = onOpen, enabled = ready, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("Otwórz w kalendarzu", textAlign = TextAlign.Center)
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
    ) {
        CalendarButton("Udostępnij", Icons.Outlined.Share, ready, Modifier, onShare)
        CalendarButton("Zapisz plik", Icons.Outlined.Save, ready, Modifier, onSave)
    }
}

@Composable
private fun CalendarButton(label: String, icon: ImageVector, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    ElektronTonalButton(onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        modifier = modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() })
}

@Composable
private fun RangeRow(title: String, detail: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = enabled, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ElektronRadio(selected, enabled)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.MM")
private val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.MM.yyyy")

private fun period(from: LocalDate, to: LocalDate): String =
    if (from.year == to.year) "${from.format(SHORT_DATE)} - ${to.format(SHORT_DATE)}" else "${from.format(LONG_DATE)} - ${to.format(LONG_DATE)}"

/** "1 lekcja", "3 lekcje", "12 lekcji", "22 lekcje". */
internal fun lessons(n: Int): String {
    val word = when {
        n == 1 -> "lekcja"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "lekcje"
        else -> "lekcji"
    }
    return "$n $word"
}
