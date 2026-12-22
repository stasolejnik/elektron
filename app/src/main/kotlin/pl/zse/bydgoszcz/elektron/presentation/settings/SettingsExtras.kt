package pl.zse.bydgoszcz.elektron.presentation.settings

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import androidx.compose.material3.SliderState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.contentDescription
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.Slider
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.size
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import pl.zse.bydgoszcz.elektron.domain.model.LessonReminders
import pl.zse.bydgoszcz.elektron.domain.model.QuietHours
import pl.zse.bydgoszcz.elektron.domain.model.ReminderMode
import pl.zse.bydgoszcz.elektron.domain.model.ReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.StartScreen
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.presentation.common.GroupedSection
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import pl.zse.bydgoszcz.elektron.presentation.common.BackgroundWork
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pl.zse.bydgoszcz.elektron.work.LessonReminderScheduler
import java.time.LocalTime
import pl.zse.bydgoszcz.elektron.BuildConfig
import pl.zse.bydgoszcz.elektron.domain.model.TransitPreferences
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import pl.zse.bydgoszcz.elektron.widget.DayPlanWidgetReceiver
import pl.zse.bydgoszcz.elektron.widget.NextLessonWidgetReceiver
import pl.zse.bydgoszcz.elektron.widget.SubstitutionsWidgetReceiver
import pl.zse.bydgoszcz.elektron.widget.TransitWidgetReceiver
import pl.zse.bydgoszcz.elektron.work.LiveLessonScheduler
import pl.zse.bydgoszcz.elektron.work.LocalNotificationSink
import android.Manifest
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.saveable.rememberSaveable

// Sekcje Ustawień dodane w 0.6: ekran startowy, przypomnienia, ciche godziny, widżety.

private val START_OPTIONS = listOf(
    StartScreen.SMART to "Automatycznie",
    StartScreen.DASHBOARD to "Strona główna",
    StartScreen.TIMETABLE to "Plan lekcji",
    StartScreen.SUBSTITUTIONS to "Zastępstwa"
)

private val REMINDER_OPTIONS = listOf(
    ReminderMode.OFF to "Wyłączone",
    ReminderMode.FIRST to "Przed pierwszą lekcją",
    ReminderMode.EVERY to "Przed każdą lekcją"
)

/** Nazwa ekranu startowego; Przejazdy przy wyłączonej zakładce - aplikacja otworzy stronę główną. */
internal fun startScreenLabel(current: StartScreen, transitTab: Boolean): String {
    val options = START_OPTIONS + if (transitTab) listOf(StartScreen.TRANSIT to "Przejazdy") else emptyList()
    return if (current == StartScreen.TRANSIT && !transitTab) "Strona główna" else options.firstOrNull { it.first == current }?.second ?: "Automatycznie"
}

/** Strona główna: ekran startowy aplikacji i karty widoczne na Starcie. */
@Composable
internal fun HomeSection(current: StartScreen, transitTab: Boolean, onChange: (StartScreen) -> Unit, cards: @Composable () -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val options = START_OPTIONS + if (transitTab) listOf(StartScreen.TRANSIT to "Przejazdy") else emptyList()
    val shown = startScreenLabel(current, transitTab)
    GroupedSection("Strona główna", icon = Icons.Outlined.Home) {
        ValueRow("Ekran startowy", shown,
            supporting = hint(if (current == StartScreen.SMART) "Plan w czasie zajęć, poza nimi strona główna" else null)) { choosing = true }
        RowDivider()
        cards()
    }
    if (choosing) {
        ChoiceDialog("Ekran startowy", options, current,
            onSelect = { onChange(it); choosing = false }, onDismiss = { choosing = false })
    }
}

/**
 * Przejazdy: zakładka i karta na stronie głównej są niezależne (włączone w nowych instalacjach);
 * przystanki można wybrać tutaj, bez otwierania zakładki.
 */
@Composable
internal fun TransitSection(
    settings: TransitViewModel.Settings,
    saving: Boolean, error: String?,
    onTab: (Boolean) -> Unit, onCard: (Boolean) -> Unit, onTransfers: (Boolean) -> Unit,
    onPick: (origin: Boolean) -> Unit, onNearby: (Boolean) -> Unit = {},
    /** null - od najbliższego kursu; minuty - kursy na czas przed lekcją. */
    onArrivalMargin: (Int?) -> Unit = {}
) {
    val prefs = settings.preferences
    val ready = settings.ready && !settings.failed && !saving
    var choosingMargin by rememberSaveable { mutableStateOf(false) }
    if (choosingMargin) ChoiceDialog("Ile przed lekcją",
        TransitPreferences.ARRIVAL_MARGINS.map { it to "$it min przed lekcją" },
        prefs.arrivalMarginMinutes ?: TransitPreferences.DEFAULT_ARRIVAL_MARGIN,
        onSelect = { onArrivalMargin(it); choosingMargin = false }, onDismiss = { choosingMargin = false })
    GroupedSection("Przejazdy", icon = Icons.Outlined.DirectionsBus,
        footer = hint("BUSearch pokazuje powroty od połowy zajęć." +
            if (prefs.showOnDashboard) " Karta od 2 godz. przed lekcjami do godziny po nich." else "")) {
        // Z "Więcej" zakładka zwykle leży w panelu, nie na samym pasku.
        val inMore = prefs.moreEnabled && "transit" in prefs.moreContent
        SwitchRow("Zakładka Przejazdy", prefs.visible, enabled = ready,
            supporting = hint(if (inMore) "W panelu „Więcej”" else "Na dolnym pasku"), onChange = onTab)
        RowDivider()
        SwitchRow("Karta na stronie głównej", prefs.showOnDashboard, enabled = ready, supporting = hint("Najbliższe kursy"), onChange = onCard)
        if (prefs.visible || prefs.showOnDashboard) {
            RowDivider()
            ValueRow("Twój przystanek", prefs.destination?.name ?: "Wybierz", enabled = ready) { onPick(false) }
            RowDivider()
            ValueRow("Przystanek przy szkole", prefs.schoolStopName ?: "Wybierz", enabled = ready) { onPick(true) }
            // Przy "Szkoła" kursy i tak są z wszystkich przystanków pod szkołą - przełącznik tylko przy wybranym.
            if (prefs.preferredOrigin != null) {
                RowDivider()
                SwitchRow("Także inne przystanki przy szkole", prefs.nearbyStops, enabled = ready,
                    supporting = hint("W promieniu 1 km od szkoły"), onChange = onNearby)
            }
            RowDivider()
            SwitchRow("Połączenia z przesiadką", prefs.allowTransfers, enabled = ready, onChange = onTransfers)
            // Domyślnie od najbliższego kursu; opcjonalnie od tego, który jest na miejscu ok. X min przed lekcją.
            RowDivider()
            val margin = prefs.arrivalMarginMinutes
            SwitchRow("Kursy na czas przed lekcją", margin != null, enabled = ready,
                supporting = hint(if (margin == null) "Od najbliższego kursu"
                    else "Przyjazd ok. $margin min przed lekcją"),
                onChange = { onArrivalMargin(if (it) TransitPreferences.DEFAULT_ARRIVAL_MARGIN else null) })
            if (margin != null) {
                RowDivider()
                ValueRow("Ile przed lekcją", "$margin min", enabled = ready) { choosingMargin = true }
            }
        }
        if (settings.failed) Text("Nie udało się odczytać ustawień Przejazdów.", modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        error?.let { Text(it, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

/** Powiadomienia o nowościach i ciche godziny w jednym miejscu. */
@Composable
internal fun NotificationsSection(
    substitutions: Boolean, announcements: Boolean, quiet: QuietHours,
    onSubs: (Boolean) -> Unit, onAnnouncements: (Boolean) -> Unit, onQuiet: (QuietHours) -> Unit,
    live: Boolean = false, onLive: (Boolean) -> Unit = {}, onLiveResume: () -> Unit = {},
    notices: Boolean = false, onNotices: (Boolean) -> Unit = {},
    updates: Boolean = false, onUpdates: (Boolean) -> Unit = {},
    unassigned: Boolean = false, onUnassigned: (Boolean) -> Unit = {}
) {
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }   // true = od, false = do
    val ctx = LocalContext.current
    // Zgoda na powiadomienia i kanał "Na żywo" - sprawdzane przy każdym powrocie z ustawień systemu.
    var liveAllowed by remember { mutableStateOf(LiveLessonScheduler.canPost(ctx)) }
    var liveDenied by remember { mutableStateOf(false) }
    var liveExact by remember { mutableStateOf(LessonReminderScheduler.canUseExactAlarms(ctx)) }
    var livePromoted by remember { mutableStateOf(LiveLessonScheduler.canPostPromoted(ctx)) }
    OnResume {
        livePromoted = LiveLessonScheduler.canPostPromoted(ctx)
        liveAllowed = LiveLessonScheduler.canPost(ctx)
        liveExact = LessonReminderScheduler.canUseExactAlarms(ctx)
        onLiveResume()
    }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        liveAllowed = LiveLessonScheduler.canPost(ctx)
        liveDenied = !granted
        if (granted) onLive(true)
    }
    // Powiadomienie o nowej wersji (tylko wersja z GitHuba): bez zgody zostaje baner na stronie głównej.
    var updatesDenied by remember { mutableStateOf(false) }
    val updatesPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> updatesDenied = !granted; if (granted) onUpdates(true) }
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    val channels = mapOf("subs" to onSubs, "other" to onUnassigned, "news" to onAnnouncements, "school" to onNotices)
    val channelPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val key = requested
        requested = null
        if (granted && key != null) channels[key]?.invoke(true)
    }
    fun changeChannel(key: String, enable: Boolean) {
        if (enable && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requested = key
            channelPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else channels.getValue(key)(enable)
    }
    GroupedSection("Powiadomienia", icon = Icons.Outlined.Notifications) {
        SystemNotificationStatus()
        SwitchRow("Nowe zastępstwa", substitutions, supporting = hint("Zmiany w planie Twojej klasy")) { changeChannel("subs", it) }
        RowDivider()
        SwitchRow("Zastępstwa bez przypisanej klasy", unassigned,
            supporting = hint("Zajęcia łączone mogą dotyczyć innych klas")) { changeChannel("other", it) }
        RowDivider()
        SwitchRow("Nowe ogłoszenia", announcements, supporting = hint("Wpisy na stronie szkoły")) { changeChannel("news", it) }
        RowDivider()
        SwitchRow("Informacje szkoły", notices, supporting = hint("Np. skrócone lekcje lub apel")) { changeChannel("school", it) }
        if (BuildConfig.UPDATE_CHECK) {
            RowDivider()
            SwitchRow("Nowa wersja aplikacji", updates,
                supporting = hint("Jedno powiadomienie na wersję")) { enable ->
                val needsPermission = enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                if (needsPermission) updatesPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else onUpdates(enable)
            }
            if (updatesDenied) Text("Bez zgody na powiadomienia o nowej wersji dowiesz się z baneru na stronie głównej.",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RowDivider()
        SwitchRow("Powiadomienia na żywo", live,
            supporting = hint("Bieżąca lekcja i czas do końca, bez dźwięku")
        ) { enable ->
            val needsPermission = enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
            if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else onLive(enable)
        }
        if ((live || liveDenied) && !liveAllowed) {
            Text("Bez zgody na powiadomienia (albo przy wyłączonym kanale „Na żywo: lekcje”) powiadomienie się nie pokaże.",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            ActionRow("Otwórz ustawienia powiadomień", trailingIcon = true) { openNotificationSettings(ctx) }
        }
        // Starszy Android: powiadomienie działa, ale odliczania na pasku stanu (Live Updates) system nie pokaże.
        if (live && liveAllowed && Build.VERSION.SDK_INT < 36) hint(
            "Odliczanie na pasku stanu pokazuje Android 16 i nowszy. Na tym telefonie czas widać w samym powiadomieniu.")?.let {
            Text(it,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Android 16+: odliczanie na pasku stanu (Live Updates) użytkownik może wyłączyć dla aplikacji.
        if (live && liveAllowed && livePromoted == false) {
            Text("Odliczanie na pasku stanu (Live Updates) jest wyłączone dla eLektronu w ustawieniach systemu.",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ActionRow("Pokazuj na pasku stanu", trailingChevron = true) {
                runCatching { ctx.startActivity(LiveLessonScheduler.promotedSettingsIntent(ctx)) }
                    .onFailure { openNotificationSettings(ctx) }
            }
        }
        // Bez dokładnych alarmów zmiana lekcji na przerwę może przyjść z opóźnieniem (odliczanie poniżej zera).
        if (live && liveAllowed && !liveExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Text("Bez zgody na alarmy o czasie powiadomienie może zmienić się chwilę po dzwonku.",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ActionRow("Zezwól na alarmy o czasie", trailingChevron = true) { openExactAlarmSettings(ctx) }
        }
        RowDivider()
        SwitchRow("Ciche godziny", quiet.enabled, supporting = hint("Bez dźwięku i wibracji")) { onQuiet(quiet.copy(enabled = it)) }
        if (quiet.enabled) {
            RowDivider()
            ValueRow("Od", quiet.from.toString()) { picking = true }
            RowDivider()
            ValueRow("Do", quiet.to.toString()) { picking = false }
        }
    }
    picking?.let { from ->
        TimeDialog(
            title = if (from) "Ciche godziny od" else "Ciche godziny do",
            initial = if (from) quiet.from else quiet.to,
            onPick = { t -> onQuiet(if (from) quiet.copy(from = t) else quiet.copy(to = t)); picking = null },
            onDismiss = { picking = null }
        )
    }
}

/** Praca w tle: stan sprawdzany przy każdym powrocie na ekran (zmiana w ustawieniach systemu). */
@Composable
internal fun BackgroundSection() {
    val ctx = LocalContext.current
    var unrestricted by remember { mutableStateOf(BackgroundWork.isUnrestricted(ctx)) }
    OnResume { unrestricted = BackgroundWork.isUnrestricted(ctx) }
    GroupedSection(
        "Praca w tle",
        icon = Icons.Outlined.BatteryChargingFull,
        footer = hint(if (unrestricted) null
        else "Ustaw „Bez ograniczeń”, żeby uniknąć opóźnień powiadomień i odświeżania widżetów.")
    ) {
        if (unrestricted) {
            ValueRow("Optymalizacja baterii", "Wyłączona", supporting = hint("Widżety i powiadomienia działają bez ograniczeń"), onClick = null)
        } else {
            ActionRow("Wyłącz optymalizację baterii", trailingChevron = true) { BackgroundWork.openSettings(ctx) }
            RowDivider()
            ActionRow("Poradnik dla Twojego telefonu", trailingIcon = true) { SafeUrls.open(ctx, BackgroundWork.GUIDE_URL) }
        }
    }
}

@Composable
internal fun RemindersSection(current: ReminderSettings, status: LessonReminderScheduler.Status,
    onResume: () -> Unit, onChange: (ReminderSettings) -> Unit) {
    val ctx = LocalContext.current
    var choosingMode by rememberSaveable { mutableStateOf(false) }
    var choosingMinutes by rememberSaveable { mutableStateOf(false) }
    // Zgoda na dokładne alarmy i na powiadomienia - sprawdzane przy każdym powrocie z ustawień systemu.
    var exact by remember { mutableStateOf(LessonReminderScheduler.canUseExactAlarms(ctx)) }
    var notificationsOn by remember { mutableStateOf(reminderNotificationsEnabled(ctx)) }
    OnResume {
        notificationsOn = reminderNotificationsEnabled(ctx)
        onResume()
        exact = LessonReminderScheduler.canUseExactAlarms(ctx)
    }

    val enabled = current.mode != ReminderMode.OFF
    GroupedSection("Przypomnienia o lekcjach", icon = Icons.Outlined.Alarm) {
        ValueRow("Przypomnienia", REMINDER_OPTIONS.first { it.first == current.mode }.second,
            supporting = hint(if (!enabled) "Sala i ewentualne zastępstwo" else null)) { choosingMode = true }
        if (enabled) {
            RowDivider()
            ValueRow("Ile wcześniej", "${current.minutesBefore} min") { choosingMinutes = true }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(when {
                    !notificationsOn -> "Powiadomienia zablokowane w systemie"
                    status.error -> "Nie udało się ustawić przypomnienia"
                    !status.ready -> "Sprawdzam…"
                    status.at != null -> "Najbliższe: ${pl.zse.bydgoszcz.elektron.domain.model.DateTexts.upcoming(status.at, pl.zse.bydgoszcz.elektron.domain.util.AppClock.today())}"
                    else -> "Brak nadchodzącej lekcji w zapisanym planie na najbliższe ${SchoolCalendar.LOOKAHEAD_DAYS} dni"
                }, style = MaterialTheme.typography.bodyMedium)
                if (notificationsOn && !status.error && status.at != null) {
                    status.lesson?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (notificationsOn && !exact) {
                    Text("System może opóźnić przypomnienie bez zgody na dokładne alarmy.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!notificationsOn) {
                RowDivider()
                ActionRow("Włącz powiadomienia", trailingChevron = true) { openNotificationSettings(ctx) }
            }
            if (notificationsOn && !exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                RowDivider()
                ActionRow("Zezwól na alarmy o czasie", trailingChevron = true) { openExactAlarmSettings(ctx) }
            }
        }
    }
    if (choosingMode) {
        ChoiceDialog("Przypomnienia", REMINDER_OPTIONS, current.mode,
            onSelect = { onChange(current.copy(mode = it)); choosingMode = false },
            onDismiss = { choosingMode = false })
    }
    if (choosingMinutes) {
        ChoiceDialog("Ile wcześniej", LessonReminders.MINUTE_OPTIONS.map { it to "$it min przed lekcją" }, current.minutesBefore,
            onSelect = { onChange(current.copy(minutesBefore = it)); choosingMinutes = false },
            onDismiss = { choosingMinutes = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetsSection(current: WidgetLook, onChange: (WidgetLook) -> Unit) {
    var choosingTap by rememberSaveable { mutableStateOf(false) }
    if (choosingTap) ChoiceDialog("Po dotknięciu lekcji",
        listOf(false to "Plan lekcji", true to "Szczegóły lekcji"), current.openLessonDetails,
        onSelect = { details ->
            choosingTap = false
            if (details != current.openLessonDetails) onChange(current.copy(openLessonDetails = details))
        }, onDismiss = { choosingTap = false })
    GroupedSection("Widżety", icon = Icons.Outlined.Widgets, footer = hint("W trybie Auto powyżej 40% tekst dopasuje się do tapety.")) {
        ValueRow("Po dotknięciu lekcji", if (current.openLessonDetails) "Szczegóły lekcji" else "Plan lekcji") {
            choosingTap = true
        }
        RowDivider()
        // Suwak pokazuje przezroczystość (0% = pełne tło, 100% = bez tła); zapisujemy krycie.
        // Widżety odświeżają się po puszczeniu suwaka, nie przy każdym ruchu palca.
        var transparency by remember(current.opacity) { mutableFloatStateOf((100 - current.opacity).toFloat()) }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Przezroczystość tła", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("${transparency.roundToInt()}%", style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val slider = remember { SliderState(transparency, 0, 0f..100f) }
        SideEffect { if (slider.value != transparency) slider.value = transparency }
        Slider(
            state = slider,
            onValueChange = { transparency = (it / 5f).roundToInt() * 5f },
            onValueChangeFinished = { onChange(current.copy(opacity = 100 - transparency.roundToInt())) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .semantics { contentDescription = "Przezroczystość tła widżetów" }
        )
        RowDivider()
        SwitchRow("Pokazuj salę", current.showRoom) { onChange(current.copy(showRoom = it)) }
        RowDivider()
        SwitchRow("Pokazuj nauczyciela", current.showTeacher) { onChange(current.copy(showTeacher = it)) }
    }
    Spacer(Modifier.padding(top = 16.dp))
    AddWidgetsSection()
}

/**
 * Dodanie widżetu jednym dotknięciem (Android 8+, gdy launcher na to pozwala): systemowe okno "Dodaj do ekranu
 * głównego" zamiast szukania eLektronu na liście widżetów.
 */
@Composable
private fun AddWidgetsSection() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AppWidgetManager::class.java) }
    val supported = remember(manager) {
        runCatching { manager?.isRequestPinAppWidgetSupported == true }.getOrDefault(false)
    }
    val manual = "Przytrzymaj puste miejsce na ekranie głównym i wybierz Widżety, a potem eLektron."
    if (!supported) {
        Text(manual, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp))
        return
    }
    WidgetActions { receiver ->
        val requested = runCatching { manager?.requestPinAppWidget(ComponentName(context, receiver), null, null) }
            .onFailure { Log.w("Widgets", "Nie udało się poprosić o dodanie widżetu", it) }
            .getOrNull()
        if (requested != true) Toast.makeText(context, manual, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun WidgetActions(onAdd: (Class<*>) -> Unit) {
    val widgets = remember {
        listOf(
            Triple("Plan dnia", Icons.Outlined.CalendarToday, DayPlanWidgetReceiver::class.java),
            Triple("Następna lekcja", Icons.Outlined.Schedule, NextLessonWidgetReceiver::class.java),
            Triple("Zastępstwa", Icons.Outlined.SwapHoriz, SubstitutionsWidgetReceiver::class.java),
            Triple("Przejazdy", Icons.Outlined.DirectionsBus, TransitWidgetReceiver::class.java)
        )
    }
    GroupedSection("Dodaj na ekran główny", footer = hint("Rozmiar zmienisz na ekranie głównym.")) {
        widgets.forEachIndexed { index, (label, icon, receiver) ->
            if (index > 0) RowDivider()
            ActionRow(label, leading = icon, action = Icons.Outlined.Add, clickLabel = "Dodaj widżet") {
                onAdd(receiver)
            }
        }
    }
}

/**
 * Karta klasy na górze Ustawień: od niej zależy wszystko inne. Wybór klasy w oknie (bez
 * przewijanej listy wewnątrz Ustawień), zmiana dopiero po potwierdzeniu.
 */
@Composable
internal fun ClassCard(classes: List<SchoolClass>, selectedId: String?, onSelect: (String) -> Unit, onOpenGroups: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var choosing by rememberSaveable { mutableStateOf(false) }
    val current = classes.firstOrNull { it.id == selectedId }
    GroupedSection(null) {
        Row(
            Modifier.fillMaxWidth().pressable(enabled = classes.isNotEmpty(), onClickLabel = "Zmień klasę") { choosing = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                Text(current?.shortName ?: "?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer, maxLines = 1)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(current?.let { "Klasa ${it.shortName}" } ?: "Wybierz klasę", style = MaterialTheme.typography.titleMedium)
                val detail = when {
                    classes.isEmpty() -> "Brak listy klas - pociągnij w dół na stronie głównej"
                    current != null && current.fullName != current.shortName -> current.fullName
                    else -> hint("Plan, zastępstwa i powiadomienia tej klasy")
                }
                if (detail != null) Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2
                )
            }
            if (classes.isNotEmpty()) Text("Zmień", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        RowDivider()
        ActionRow("Grupy zajęciowe", leading = Icons.Outlined.Group, supporting = hint("Wybierz swoje zajęcia"), trailingChevron = true, onClick = onOpenGroups)
    }
    // Zmiana klasy pobiera dane od nowa i otwiera krok grup bez cofania - jedno przypadkowe
    // dotknięcie na liście było dawniej od razu zmianą klasy.
    // Id, nie obiekt - okno potwierdzenia przetrwa obrót ekranu.
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = classes.firstOrNull { it.id == pendingId }
    if (choosing) {
        ChoiceDialog("Twoja klasa", classes.map { it.id to it.fullName }, selectedId ?: "",
            onSelect = { id ->
                choosing = false
                if (id != selectedId) pendingId = id
            }, onDismiss = { choosing = false })
    }
    pending?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingId = null },
            title = { Text("Zmienić klasę na ${target.fullName}?") },
            text = { Text("Aplikacja pobierze plan i zastępstwa tej klasy i poprosi o wybór grup. Grupy obecnej klasy zostaną zapamiętane.") },
            confirmButton = { TextButton(onClick = { pendingId = null; onSelect(target.id) }) { Text("Zmień klasę") } },
            dismissButton = { TextButton(onClick = { pendingId = null }) { Text("Anuluj") } }
        )
    }
}

/** Wiersz "etykieta ... wartość" otwierający wybór ([onClick] null - tylko informacja). */
@Composable
internal fun ValueRow(label: String, value: String, supporting: String? = null, enabled: Boolean = true, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(enabled = enabled, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val labelColor = if (enabled) colors.onSurface else colors.onSurfaceVariant
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth / LocalDensity.current.fontScale < 280.dp) {
                Column {
                    RowLabel(label, supporting, labelColor, Modifier.fillMaxWidth())
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp))
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                RowLabel(label, supporting, labelColor, Modifier.weight(1f).padding(end = 12.dp))
                Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End, modifier = Modifier.widthIn(max = minOf(180.dp, this@BoxWithConstraints.maxWidth * 0.52f)))
            }
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = colors.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp).size(22.dp))
    }
}

@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // Długie listy (klasy) przewijają się wewnątrz okna, od razu przy zaznaczonej pozycji.
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = (options.indexOfFirst { it.first == selected } - 2).coerceAtLeast(0)
            )
            LazyColumn(Modifier.selectableGroup(), state = listState) {
                items(options) { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = value == selected, role = Role.RadioButton) { onSelect(value) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(title: String, initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        // TimeInput zamiast tarczy zegara - tarcza nie mieści się w oknie na wąskich ekranach.
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}

@Composable
internal fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(block)   // bez tego obserwator wołałby blok z pierwszym stanem
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) latest() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

internal fun reminderNotificationsEnabled(ctx: Context): Boolean =
    NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
        (ctx.getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(LocalNotificationSink.CHANNEL_REMINDERS)
            ?.importance != NotificationManager.IMPORTANCE_NONE)

/** Systemowe ustawienia powiadomień eLektronu. */
internal fun openNotificationSettings(ctx: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(intent) }
        .onFailure {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}

/** Android 12+: systemowa zgoda "Alarmy i przypomnienia" dla eLektronu. */
private fun openExactAlarmSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(intent) }
        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
