package pl.zse.bydgoszcz.elektron.presentation.timetable

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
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
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState

/**
 * Eksport planu do kalendarza: zakres, przypomnienie i plik .ics - otwarcie w aplikacji kalendarza,
 * udostępnienie albo zapis. Same lekcje z planu (z grupami użytkownika), bez zastępstw i notatek.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarExportSheet(
    load: suspend (CalendarExport.Range) -> TimetableViewModel.CalendarLessons?,
    styles: Map<String, SubjectStyle>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by rememberSaveable { mutableStateOf(CalendarExport.Range.FOUR_WEEKS) }
    var reminder by rememberSaveable { mutableStateOf<Int?>(null) }
    // Zakresy liczone od razu wszystkie - przy wyborze widać daty i liczbę lekcji każdego.
    var loaded by remember { mutableStateOf<Map<CalendarExport.Range, TimetableViewModel.CalendarLessons?>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        loaded = CalendarExport.Range.entries.associateWith { r -> runCatchingCancellable { load(r) }.getOrNull() }
    }
    val current = loaded?.get(range)

    suspend fun file(): Pair<String, String>? {
        val data = current ?: return null
        val events = withContext(Dispatchers.Default) { CalendarExport.events(data.lessons, styles) }
        val short = data.className?.let(ClassNames::shortName)?.takeIf { it.isNotBlank() }
        val name = "Plan lekcji" + (short?.let { " $it" } ?: "")
        val content = withContext(Dispatchers.Default) {
            CalendarExport.ics(events, name, Instant.ofEpochMilli(AppClock.millis()), reminder)
        }
        val fileName = "plan-lekcji" + (short?.filter { it.isLetterOrDigit() }?.let { "-$it" } ?: "") + ".ics"
        return fileName to content
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            message = runCatchingCancellable {
                val (_, content) = file() ?: error("brak planu")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(content.toByteArray()) }
                        ?: error("brak dostępu do pliku")
                }
                "Zapisano plik. Otwórz go w aplikacji kalendarza albo zaimportuj na komputerze (np. calendar.google.com, Ustawienia → Importuj i eksportuj)."
            }.getOrElse { "Nie udało się zapisać pliku." }
            busy = false
        }
    }

    fun withFile(action: (Uri, String) -> Unit) {
        scope.launch {
            busy = true
            message = null
            runCatchingCancellable {
                val (fileName, content) = file() ?: error("brak planu")
                val uri = withContext(Dispatchers.IO) { cacheFile(context, fileName, content) }
                action(uri, fileName)
            }.onFailure { if (message == null) message = "Nie udało się przygotować pliku." }
            busy = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Eksport do kalendarza", style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() })
            val short = loaded?.values?.firstNotNullOfOrNull { it?.className }?.let(ClassNames::shortName)
            Text(
                "Lekcje z planu" + (short?.let { " klasy $it" } ?: "") + " z Twoimi grupami, bez zastępstw i notatek. " +
                    "Plik .ics otworzysz w aplikacji kalendarza albo zaimportujesz na komputerze.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SectionLabel("Zakres")
            Column(Modifier.selectableGroup()) {
                CalendarExport.Range.entries.forEach { r ->
                    val data = loaded?.get(r)
                    RangeRow(
                        title = when (r) {
                            CalendarExport.Range.WEEK -> "Do końca tygodnia"
                            CalendarExport.Range.FOUR_WEEKS -> "4 tygodnie"
                            CalendarExport.Range.SCHOOL_YEAR -> "Do końca roku szkolnego"
                        },
                        detail = when {
                            loaded == null -> "Liczę lekcje…"
                            data == null -> "Brak zapisanego planu"
                            else -> "${period(data.from, data.to)} · ${lessons(data.lessons.size)}"
                        },
                        selected = range == r,
                        onClick = { range = r }
                    )
                }
            }

            SectionLabel("Przypomnienie przed lekcją")
            val reminders = listOf<Int?>(null, 5, 10, 15)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                reminders.forEachIndexed { index, minutes ->
                    SegmentedButton(
                        selected = reminder == minutes,
                        onClick = { reminder = minutes },
                        shape = SegmentedButtonDefaults.itemShape(index, reminders.size),
                        label = { Text(minutes?.let { "$it min" } ?: "Bez", maxLines = 1) }
                    )
                }
            }

            Text(
                buildString {
                    append("Pomijane są święta, przerwy świąteczne, ferie i wakacje. Dni wolnych ustalanych przez dyrektora " +
                        "aplikacja nie zna. ")
                    if (range != CalendarExport.Range.WEEK) append("Dalsze tygodnie mają plan ostatniego zapisanego tygodnia - " +
                        "po zmianie planu w szkole wyeksportuj go ponownie. ")
                    append("Najwygodniej wczytać plik do osobnego kalendarza: łatwo go potem usunąć albo podmienić.")
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }

            val ready = current != null && current.lessons.isNotEmpty() && !busy
            Button(
                onClick = {
                    withFile { uri, _ ->
                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/calendar")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(view)
                        } catch (_: ActivityNotFoundException) {
                            message = "Żadna aplikacja na telefonie nie otwiera plików kalendarza. Zapisz plik i zaimportuj go " +
                                "na komputerze (np. calendar.google.com, Ustawienia → Importuj i eksportuj)."
                        }
                    }
                },
                enabled = ready,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Otwórz w kalendarzu")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        withFile { uri, fileName ->
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/calendar"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_SUBJECT, fileName)
                                clipData = ClipData.newRawUri(fileName, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Udostępnij plan w kalendarzu"))
                        }
                    },
                    enabled = ready,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Udostępnij", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val short = current?.className?.let(ClassNames::shortName)?.filter { it.isLetterOrDigit() }
                        saver.launch("plan-lekcji" + (short?.takeIf { it.isNotEmpty() }?.let { "-$it" } ?: "") + ".ics")
                    },
                    enabled = ready,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Zapisz plik", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() })
}

@Composable
private fun RangeRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Plik w pamięci podręcznej (cache/calendar) udostępniany przez FileProvider. */
private fun cacheFile(context: Context, fileName: String, content: String): Uri {
    val dir = File(context.cacheDir, "calendar").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // tylko ostatni eksport
    val file = File(dir, fileName).apply { writeText(content) }
    return FileProvider.getUriForFile(context, CalendarFileProvider.authority(context.packageName), file)
}

private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.MM")
private val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.MM.yyyy")

private fun period(from: LocalDate, to: LocalDate): String =
    if (from.year == to.year) "${from.format(SHORT_DATE)}-${to.format(SHORT_DATE)}" else "${from.format(LONG_DATE)}-${to.format(LONG_DATE)}"

/** "1 lekcja", "3 lekcje", "12 lekcji", "22 lekcje". */
internal fun lessons(n: Int): String {
    val word = when {
        n == 1 -> "lekcja"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "lekcje"
        else -> "lekcji"
    }
    return "$n $word"
}
