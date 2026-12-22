package pl.zse.bydgoszcz.elektron.presentation.settings


import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import android.widget.Toast
import pl.zse.bydgoszcz.elektron.crash.ReportDialog
import pl.zse.bydgoszcz.elektron.crash.CrashReport
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.BuildConfig
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import pl.zse.bydgoszcz.elektron.presentation.common.GroupedSection
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.foundation.background
import androidx.compose.animation.togetherWith
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.timetable.LessonNotesLibrary
import pl.zse.bydgoszcz.elektron.presentation.timetable.LessonNotesViewModel
import pl.zse.bydgoszcz.elektron.presentation.transit.StopPicker
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitVisibilitySection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.saveable.rememberSaveable

internal const val REPO_URL = "https://github.com/stasolejnik/elektron"
internal const val PRIVACY_URL = "https://github.com/stasolejnik/elektron/blob/main/PRYWATNOSC.md"
internal const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

/** Kategorie Ustawień - każda ma własną stronę. Kolejność: co dostajesz, co widzisz, sprawy techniczne. */
internal enum class SettingsPage(val title: String) {
    NOTIFICATIONS("Powiadomienia"), HOME("Strona główna"), LOOK("Wygląd"), PLAN("Plan lekcji"),
    TRANSIT("Przejazdy"), BAR("Pasek nawigacji"), WIDGETS("Widżety"),
    BACKGROUND("Praca w tle"), UPDATES("Aktualizacje"), DATA("Dane"), ABOUT("O aplikacji"), DEV("Tryb dewelopera")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenGroups: () -> Unit = {},
    onOpenSubjects: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    transitViewModel: TransitViewModel = hiltViewModel(),
    /** Zakładka Ustawienia jest na ekranie (po przejściu do innej zakładki otwarta podstrona się zamyka). */
    shown: Boolean = true
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val transitSettings by transitViewModel.settings.collectAsStateWithLifecycle()
    var transitPicker by rememberSaveable { mutableIntStateOf(0) }
    if (transitPicker != 0) StopPicker(transitViewModel, origin = transitPicker == 2) { transitPicker = 0 }
    // Tryb dewelopera.
    val devMode by viewModel.devMode.collectAsStateWithLifecycle()
    val notesViewModel: LessonNotesViewModel = hiltViewModel()
    val notesState by notesViewModel.state.collectAsStateWithLifecycle()
    var showNotes by rememberSaveable { mutableStateOf(false) }
    if (showNotes) LessonNotesLibrary(
        notesState.notes.filter { it.classId == state.selectedClassId }, notesViewModel) { showNotes = false }
    val noteError by notesViewModel.settingsError.collectAsStateWithLifecycle()
    val settingError by viewModel.settingError.collectAsStateWithLifecycle()
    val devMessage by viewModel.devMessage.collectAsStateWithLifecycle()
    val toastContext = LocalContext.current
    var toast by remember { mutableStateOf<Toast?>(null) }
    val showToast: (String) -> Unit = { text ->
        toast?.cancel()
        toast = Toast.makeText(toastContext, text, Toast.LENGTH_SHORT).also { it.show() }
    }
    LaunchedEffect(settingError) { settingError?.let { showToast(it); viewModel.settingError.value = null } }
    LaunchedEffect(noteError) { noteError?.let { showToast(it); notesViewModel.settingsError.value = null } }
    LaunchedEffect(devMessage) {
        devMessage?.let { showToast(it); viewModel.consumeDevMessage() }
    }
    val feedbackReport by viewModel.feedbackReport.collectAsStateWithLifecycle()
    feedbackReport?.let { report ->
        ReportDialog(
            title = "Zgłoś problem",
            intro = "Opisz w wiadomości, co nie działa. Raport techniczny poniżej zostanie dołączony.",
            report = report,
            issueUrl = CrashReport.feedbackUrl(
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.FLAVOR,
                Build.VERSION.RELEASE ?: "?", Build.VERSION.SDK_INT, "${Build.MANUFACTURER} ${Build.MODEL}"
            ),
            onDismiss = viewModel::closeFeedback
        )
    }

    // Otwarta kategoria (null - lista kategorii). Wstecz wraca do listy - tylko na widocznej zakładce,
    // inaczej przechwytywałoby cofanie na sąsiedniej (pager trzyma ją w pamięci).
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Po wyjściu z Ustawień do innej zakładki wracają od głównej listy (dawniej od ostatnio otwartej podstrony).
    LaunchedEffect(shown) { if (!shown) page = null }
    LaunchedEffect(devMode) { if (page == SettingsPage.DEV && !devMode) page = null }
    val visible = LocalScreenVisible.current
    BackHandler(enabled = page != null && visible) { page = null }

    // Lista kategorii pamięta przewinięcie i zwinięty tytuł - po powrocie ze strony kategorii jest tam, gdzie była.
    val homeList = rememberLazyListState()
    val homeBar = rememberTopAppBarState()
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = targetState != null
            (slideInHorizontally(tween(260)) { if (forward) it / 3 else -it / 3 } +
                fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(260)) { if (forward) -it / 3 else it / 3 } +
                    fadeOut(tween(160)))
        },
        label = "settings-page"
    ) { current ->
        if (current == null) SettingsHome(state, transitSettings.preferences, devMode, viewModel::setClass, onOpenGroups, homeList, homeBar) { page = it }
        else SettingsSubpage(current.title, onBack = { page = null }) {
            when (current) {
                SettingsPage.NOTIFICATIONS -> {
                    item(key = "notifications") {
                        NotificationsSection(state.notifSubs, state.notifAnn, state.quiet,
                            onSubs = viewModel::setNotifSubs, onAnnouncements = viewModel::setNotifAnn, onQuiet = viewModel::setQuietHours,
                            live = state.liveNotifications, onLive = { viewModel.setLiveNotifications(it) },
                            onLiveResume = { viewModel.refreshLiveNotifications() },
                            notices = state.notifyNotices, onNotices = viewModel::setNotifNotices,
                            updates = state.notifyUpdates, onUpdates = viewModel::setNotifyUpdates,
                            unassigned = state.notifUnassigned, onUnassigned = viewModel::setNotifUnassigned)
                    }
                    item(key = "reminders") {
                        val reminderStatus by viewModel.reminderStatus.collectAsStateWithLifecycle()
                        RemindersSection(state.reminder, reminderStatus, viewModel::refreshReminderStatus) { viewModel.setReminder(it) }
                    }
                    item(key = "notes") {
                        NoteRemindersSection(notesState.enabled, notesState.ready && !notesState.error, notesState.timing,
                            notesViewModel::setReminderTiming, notesViewModel::refreshReminders, notesViewModel::setReminders,
                            notesState.retention, notesViewModel::setRetention) { showNotes = true }
                    }
                }
                SettingsPage.HOME -> item(key = "home") {
                    HomeSection(state.startScreen, transitTab = transitSettings.preferences.visible, onChange = viewModel::setStartScreen) {
                        SwitchRow("Następna lekcja", state.showNextLesson) { viewModel.setShowNextLesson(it) }
                        RowDivider()
                        SwitchRow("Kolejna lekcja", state.showFollowingLesson, enabled = state.showNextLesson,
                            supporting = hint("Druga z najbliższych lekcji")) { viewModel.setShowFollowingLesson(it) }
                        RowDivider()
                        SwitchRow("Czas do końca lekcji", state.showDayEnd,
                            supporting = hint("Do końca dnia w szkole, także w widżecie")) { viewModel.setShowDayEnd(it) }
                        RowDivider()
                        SwitchRow("Zastępstwa", state.showSubstitutions) { viewModel.setShowSubstitutions(it) }
                        RowDivider()
                        SwitchRow("Najnowsze ogłoszenia", state.showAnnouncements) { viewModel.setShowAnnouncements(it) }
                        RowDivider()
                        SwitchRow("Informacje szkoły w ogłoszeniach", state.showNotices,
                            supporting = hint("Także w zakładce Ogłoszenia")) { viewModel.setShowNotices(it) }
                        RowDivider()
                        SwitchRow("Przejazdy", transitSettings.preferences.showOnDashboard,
                            enabled = transitSettings.ready && !transitSettings.failed,
                            supporting = hint("Dojazd i powrót ze szkoły")) { transitViewModel.setShowOnDashboard(it) }
                    }
                }
                SettingsPage.LOOK -> {
                    item(key = "look") {
                        GroupedSection("Wygląd", icon = Icons.Outlined.Palette,
                            footer = hint("Kolory dotyczą też widżetów.")) {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                val options = listOf(ThemeMode.SYSTEM to "Auto", ThemeMode.LIGHT to "Jasny", ThemeMode.DARK to "Ciemny")
                                options.forEachIndexed { i, (mode, label) ->
                                    SegmentedButton(
                                        selected = state.themeMode == mode,
                                        onClick = { viewModel.setTheme(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                        icon = {}
                                    ) {
                                        // Przy dużych literach nazwa maleje zamiast dzielić się na dwie linie ("Ciem-ny").
                                        val size = LocalTextStyle.current.fontSize
                                        Text(label, maxLines = 1, autoSize = remember(size) {
                                            TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size, stepSize = 0.5.sp)
                                        })
                                    }
                                }
                            }
                            // Kolory akcentu i wyglądy zawsze widoczne. Przy kolorach z tapety żaden nie jest
                            // zaznaczony, a wybór wyłącza kolory z tapety.
                            RowDivider()
                            val wallpaper = state.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            AccentPicker(state.accent, wallpaperActive = wallpaper) {
                                viewModel.setAccent(it)
                                if (wallpaper) viewModel.setDynamicColor(false)
                            }
                            RowDivider()
                            LookPicker(state.baseLook, state.accent, wallpaperActive = wallpaper) {
                                viewModel.setLook(it)
                                if (wallpaper) viewModel.setDynamicColor(false)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                RowDivider()
                                SwitchRow("Kolory z tapety", state.dynamicColor, supporting = hint("Zastępują wybrane tło i akcent")) { viewModel.setDynamicColor(it) }
                            }
                        }
                    }
                    item(key = "substitution_color") {
                        GroupedSection("Zastępstwa", footer = hint("Kolor zastępstw działa też przy kolorach z tapety.")) {
                            SubstitutionColorPicker(state.accent,
                                wallpaperActive = state.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { viewModel.setAccent(it) }
                        }
                    }
                    item(key = "icon") { GroupedSection("Ikona aplikacji") { AppIconRow() } }
                    item(key = "hints") {
                        GroupedSection(null) {
                            SwitchRow("Pokazuj podpowiedzi", state.showHints,
                                supporting = hint("Krótkie wyjaśnienia w całej aplikacji")) { viewModel.setShowHints(it) }
                        }
                    }
                }
                SettingsPage.PLAN -> item(key = "plan") {
                    val look = state.look
                    GroupedSection("Plan lekcji", icon = Icons.Outlined.CalendarMonth) {
                        ActionRow("Przedmioty i nauczyciele", leading = Icons.Outlined.Edit, trailingChevron = true,
                            supporting = hint("Własne nazwy i kolory w planie"), onClick = onOpenSubjects)
                        RowDivider()
                        SwitchRow("Pokazuj salę", look.showRoom) { viewModel.setTimetableLook(look.copy(showRoom = it)) }
                        RowDivider()
                        SwitchRow("Pokazuj nauczyciela", look.showTeacher) { viewModel.setTimetableLook(look.copy(showTeacher = it)) }
                    }
                }
                SettingsPage.TRANSIT -> item(key = "transit") {
                    val transitSaving by transitViewModel.saving.collectAsStateWithLifecycle()
                    val transitError by transitViewModel.settingsError.collectAsStateWithLifecycle()
                    TransitSection(transitSettings, transitSaving, transitError,
                        onTab = { transitViewModel.setTabVisible("transit", it) },
                        onCard = transitViewModel::setShowOnDashboard,
                        onTransfers = transitViewModel::setAllowTransfers,
                        onNearby = transitViewModel::setNearbyStops,
                        onArrivalMargin = transitViewModel::setArrivalMargin,
                        onPick = { origin -> transitViewModel.query.value = ""; transitPicker = if (origin) 2 else 1 })
                }
                SettingsPage.BAR -> item(key = "bar") { TransitVisibilitySection(transitViewModel) }
                SettingsPage.WIDGETS -> item(key = "widgets") { WidgetsSection(state.widgetLook) { viewModel.setWidgetLook(it) } }
                SettingsPage.BACKGROUND -> item(key = "background") { BackgroundSection() }
                SettingsPage.UPDATES -> item(key = "updates") { UpdatesSection(state, viewModel) }
                SettingsPage.DATA -> item(key = "data") { DataSection(viewModel) }
                SettingsPage.ABOUT -> item(key = "about") { AboutSection(viewModel, devMode, showToast) }
                SettingsPage.DEV -> item(key = "dev") { DevSection(viewModel) }
            }
        }
    }
}
