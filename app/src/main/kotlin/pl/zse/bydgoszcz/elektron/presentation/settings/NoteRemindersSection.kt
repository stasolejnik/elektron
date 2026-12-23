package pl.zse.bydgoszcz.elektron.presentation.settings

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import android.app.NotificationManager
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminderSettings
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import pl.zse.bydgoszcz.elektron.presentation.common.*
import pl.zse.bydgoszcz.elektron.work.LocalNotificationSink
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.ui.Modifier
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton

private val NoteRetention.label: String
    get() = when (days) {
        null -> "Nigdy"
        1 -> "1 dzień"
        else -> "$days dni"
    }

@Composable
internal fun NoteRemindersSection(
    enabled: Boolean, ready: Boolean, timing: NoteReminderSettings,
    onTimingChange: (NoteReminderSettings) -> Unit, onResume: () -> Unit, onChange: (Boolean) -> Unit,
    retention: NoteRetention, onRetention: (NoteRetention) -> Unit, onOpenNotes: () -> Unit
) {
    var choosingRetention by rememberSaveable { mutableStateOf(false) }
    var pendingRetention by rememberSaveable { mutableStateOf<NoteRetention?>(null) }
    var choosingMode by rememberSaveable { mutableStateOf(false) }
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    var choosingMinutes by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    fun canNotify() = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(LocalNotificationSink.CHANNEL_NOTES)?.importance != NotificationManager.IMPORTANCE_NONE
    var allowed by remember { mutableStateOf(canNotify()) }
    OnResume { allowed = canNotify(); onResume() }
    GroupedSection("Notatki do lekcji", icon = Icons.Outlined.EditNote,
        footer = hint("Przytrzymaj przyszłą lekcję, żeby dodać notatkę.")) {
        if (!ready) Text("Nie udało się jeszcze odczytać notatek.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        ActionRow("Moje notatki", leading = Icons.Outlined.EditNote, trailingChevron = true, enabled = ready) { onOpenNotes() }
        RowDivider()
        ValueRow("Usuwaj starsze niż", retention.label, enabled = ready) { choosingRetention = true }
        RowDivider()
        SwitchRow("Przypomnienia o notatkach", enabled, enabled = ready, onChange = onChange)
        if (enabled) {
            RowDivider()
            ValueRow("Kiedy", if (timing.previousDay) "Dzień wcześniej" else "Przed lekcją") { choosingMode = true }
            RowDivider()
            if (timing.previousDay) ValueRow("Godzina", timing.time.toString()) { choosingTime = true }
            else ValueRow("Ile wcześniej", "${timing.minutesBefore} min") { choosingMinutes = true }
        }
        if (enabled && !allowed) {
            RowDivider()
            ActionRow("Włącz powiadomienia", trailingChevron = true) { openNotificationSettings(context) }
        }
    }
    if (choosingRetention && ready) ChoiceDialog(
        "Usuwaj notatki starsze niż", NoteRetention.entries.map { it to it.label }, retention,
        onSelect = { selected ->
            choosingRetention = false
            if (selected != retention) {
                if (selected == NoteRetention.FOREVER) onRetention(selected)
                else pendingRetention = selected
            }
        },
        onDismiss = { choosingRetention = false }
    )
    pendingRetention?.takeIf { ready }?.let { selected ->
        val scope = if (selected == NoteRetention.TODAY) "z poprzednich dni" else "starsze niż ${selected.label}"
        ElektronDialog(
            onDismissRequest = { pendingRetention = null },
            title = { Text("Włączyć usuwanie?") },
            text = { Text("Notatki $scope znikną od razu ze wszystkich klas. Liczy się data lekcji. Tej operacji nie można cofnąć.",
                modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { ElektronTextButton(onClick = {
                pendingRetention = null
                onRetention(selected)
            }, destructive = true) { Text("Włącz i usuń") } },
            dismissButton = { ElektronTextButton(onClick = { pendingRetention = null }) { Text("Anuluj") } }
        )
    }
    if (choosingMode) ChoiceDialog("Kiedy przypominać", listOf(true to "Dzień wcześniej", false to "Przed lekcją"), timing.previousDay,
        onSelect = { onTimingChange(timing.copy(previousDay = it)); choosingMode = false }, onDismiss = { choosingMode = false })
    if (choosingTime) TimeDialog("Godzina przypomnienia", timing.time,
        onPick = { onTimingChange(timing.copy(time = it)); choosingTime = false }, onDismiss = { choosingTime = false })
    if (choosingMinutes) ChoiceDialog("Ile wcześniej", NoteReminderSettings.MINUTE_OPTIONS.map { it to "$it min przed lekcją" }, timing.minutesBefore,
        onSelect = { onTimingChange(timing.copy(minutesBefore = it)); choosingMinutes = false }, onDismiss = { choosingMinutes = false })
}
