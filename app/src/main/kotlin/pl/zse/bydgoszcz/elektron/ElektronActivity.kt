package pl.zse.bydgoszcz.elektron

import pl.zse.bydgoszcz.elektron.data.repository.LessonNotesRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import pl.zse.bydgoszcz.elektron.presentation.common.Personalization
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.time.Duration
import java.time.ZonedDateTime
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateRepository
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.runtime.CompositionLocalProvider
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import pl.zse.bydgoszcz.elektron.crash.CrashReporter
import pl.zse.bydgoszcz.elektron.crash.CrashReportDialog
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.compose.runtime.DisposableEffect
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import pl.zse.bydgoszcz.elektron.presentation.common.ChangelogDialog
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronAppViewModel
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.presentation.groups.GroupsScreen
import pl.zse.bydgoszcz.elektron.presentation.navigation.ElektronNavHost
import pl.zse.bydgoszcz.elektron.presentation.setup.SetupScreen
import pl.zse.bydgoszcz.elektron.work.LocalNotificationSink
import pl.zse.bydgoszcz.elektron.domain.model.LessonLinks
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.presentation.common.OpenAndroidDialog
import pl.zse.bydgoszcz.elektron.presentation.common.OpenAndroidNotice
import pl.zse.bydgoszcz.elektron.work.NoteReminderScheduler
import android.content.pm.PackageManager
import pl.zse.bydgoszcz.elektron.presentation.common.DialogText
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import androidx.compose.material3.Text
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassWindow
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton
import androidx.compose.runtime.produceState

internal fun openedFromRecents(intent: Intent?): Boolean =
    intent != null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0

@AndroidEntryPoint
class ElektronActivity : ComponentActivity() {

    @Inject lateinit var updateRepo: UpdateRepository
    @Inject lateinit var coordinator: SyncCoordinator

    private val appViewModel: ElektronAppViewModel by viewModels()
    @Inject lateinit var lessonNotes: LessonNotesRepository
    private val pendingDeepLink = MutableStateFlow<String?>(null)
    /** Komunikat o weryfikacji deweloperów Androida czeka na pokazanie (sprawdzane przy każdym otwarciu). */
    private val openAndroidDue = MutableStateFlow(false)

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Tylko przy pierwszym utworzeniu Activity. Przy odtworzeniu (np. obrót ekranu)
        // intent jest ten sam — dawniej deep link wykonywał się ponownie (dla linku http:
        // ponowne otwarcie przeglądarki), a prośba o uprawnienie pojawiała się od nowa.
        Log.i(TAG, "onCreate (odtworzenie: ${savedInstanceState != null})")
        // Z listy ostatnich aplikacji system podaje pierwszy intent zadania (np. sprzed kilku dni, z powiadomienia) -
        // to zwykłe otwarcie, a nie drugie dotknięcie tego odnośnika.
        if (savedInstanceState == null && !openedFromRecents(intent)) {
            pendingDeepLink.value = resolveDeepLink(intent)
        }

        // Powrót do aplikacji i północ podczas korzystania z niej, również bez internetu.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                runCatchingCancellable {
                    lessonNotes.retention.collectLatest { retention ->
                        if (retention.days == null) return@collectLatest
                        while (true) {
                            val now = ZonedDateTime.now(AppClock.schoolZone)
                            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(AppClock.schoolZone)
                            lessonNotes.prunePastNotes()
                            delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
                        }
                    }
                }.onFailure { Log.w(TAG, "Nie udało się odświeżyć notatek", it) }
            }
        }
        setContent {
            val state by appViewModel.state.collectAsStateWithLifecycle()
            val permissionPrefs = remember { getSharedPreferences("notification_permission", MODE_PRIVATE) }
            var explainNotifications by remember { mutableStateOf(false) }
            LaunchedEffect(state.isReady, state.selectedClassId, state.groupsConfiguredFor) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && state.isReady &&
                    state.selectedClassId != null && state.groupsConfiguredFor == state.selectedClassId &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                    !permissionPrefs.getBoolean("explained", false)) explainNotifications = true
            }
            val operationError by coordinator.operationError.collectAsStateWithLifecycle()
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            val personalization by appViewModel.personalization.collectAsStateWithLifecycle()
            val tourPending by appViewModel.tourPending.collectAsStateWithLifecycle()
            val openAndroid by openAndroidDue.collectAsStateWithLifecycle()
            // Raport z poprzedniej awarii (jeśli była) - pokazywany raz, potem usuwany.
            var crashReport by remember { mutableStateOf(CrashReporter.pending(this@ElektronActivity)) }
            // Czeka na wczytanie wyglądu (inaczej okno przebudowałoby się w oczach), ale krótko: ma się pokazać także wtedy,
            // gdy awarią kończy się samo wczytywanie danych.
            val crashReportDue by produceState(false, state.isReady) {
                if (!state.isReady) delay(2_000)
                value = true
            }
            val dark = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(Unit) { appViewModel.ensureLastSeenInitialized() }
            // Kolor ikon pasków systemowych wg motywu APLIKACJI, nie systemu. Dawniej przy
            // ciemnym motywie systemu i jasnym w appce ikony zegara/baterii były białe na
            // jasnym tle (niewidoczne) — i odwrotnie.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                )
                onDispose { }
            }

            ElektronTheme(darkTheme = dark, dynamicColor = state.dynamicColor, accent = state.accent, look = state.look, glass = state.glass) { GlassWindow {
                CompositionLocalProvider(LocalPersonalization provides (personalization ?: Personalization())) {
                    // Po kolei: najpierw raport awarii i "Co nowego", dopiero potem prośba
                    // o powiadomienia (dawniej dwa okna naraz po aktualizacji).
                    if (explainNotifications && crashReport == null && state.changelogToShow.isEmpty() && !tourPending && !openAndroid) ElektronDialog(
                        onDismissRequest = { explainNotifications = false; permissionPrefs.edit().putBoolean("explained", true).apply() },
                        title = { Text("Powiadomienia o\u00A0zastępstwach") },
                        text = { DialogText("Damy znać, gdy pojawi się nowe zastępstwo dla Twojej klasy i grup. Ogłoszenia oraz przypomnienia o lekcjach i notatkach włączysz osobno w Ustawieniach.") },
                        confirmButton = { ElektronTextButton(onClick = {
                            explainNotifications = false; permissionPrefs.edit().putBoolean("explained", true).apply()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }) { Text("Zezwól") } },
                        dismissButton = { ElektronTextButton(onClick = {
                            explainNotifications = false; permissionPrefs.edit().putBoolean("explained", true).apply()
                        }) { Text("Później") } }
                    )
                    when {
                        // Start: kółko dopiero, gdy wczytywanie trwa dłużej (zwykle to ułamek sekundy).
                        !state.isReady || personalization == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            DelayedLoading { CircularProgressIndicator() }
                        }
                        state.selectedClassId == null -> SetupScreen()
                        // Po wyborze klasy (w Setup albo w Ustawieniach) — krok wyboru grup.
                        state.groupsConfiguredFor != state.selectedClassId -> GroupsScreen(asSetupStep = true)
                        else -> ElektronNavHost(
                            deepLink = deepLink,
                            onDeepLinkConsumed = { pendingDeepLink.value = null },
                            startRoute = state.startRoute,
                            // Przewodnik po świeżej instalacji (po klasie i grupach), przed prośbą o powiadomienia.
                            autoTour = tourPending && crashReport == null && state.changelogToShow.isEmpty(),
                            onTourFinished = appViewModel::finishTour
                        )
                    }

                    operationError?.let { message ->
                        ElektronDialog(
                            onDismissRequest = coordinator::consumeOperationError,
                            title = { Text("Zmiana nie została zakończona") },
                            text = { DialogText(message) },
                            confirmButton = { ElektronTextButton(onClick = coordinator::consumeOperationError) {
                                Text("OK")
                            } }
                        )
                    }
                    crashReport?.takeIf { crashReportDue }?.let { report ->
                        CrashReportDialog(report = report, onDismiss = {
                            CrashReporter.clear(this@ElektronActivity)
                            crashReport = null
                        })
                    }

                    if (crashReport == null && state.changelogToShow.isNotEmpty()) {
                        ChangelogDialog(
                            entries = state.changelogToShow,
                            onDismiss = { appViewModel.markChangelogSeen() }
                        )
                    }
                    // Po "Co nowego" i przewodniku, przed prośbą o powiadomienia; nie na ekranach wyboru klasy i grup.
                    if (openAndroid && state.isReady && crashReport == null && state.changelogToShow.isEmpty() && !tourPending &&
                        state.selectedClassId != null && state.groupsConfiguredFor == state.selectedClassId) {
                        OpenAndroidDialog(onDismiss = {
                            OpenAndroidNotice.markShown(this@ElektronActivity)
                            openAndroidDue.value = false
                        })
                    }
                }
            } }
        }
    }

    /**
     * Nowa wersja na GitHubie: przy każdym powrocie do aplikacji (najwyżej co 12 h - limit
     * w UpdateRepository). Dawniej tylko przy starcie procesu, a proces żyje nieraz tygodniami.
     */
    @Inject lateinit var noteReminders: NoteReminderScheduler

    override fun onStart() {
        super.onStart()
        noteReminders.requestReschedule(force = true)
        openAndroidDue.value = OpenAndroidNotice
            .isDue(this, AppClock.today())
        if (BuildConfig.UPDATE_CHECK) lifecycleScope.launch { updateRepo.check(force = false) }
        // Świeże dane od razu po otwarciu (nie dopiero przy synchronizacji w tle).
        lifecycleScope.launch {
            runCatchingCancellable { coordinator.syncOnOpen() }
                .onFailure { Log.w(TAG, "Odświeżenie przy otwarciu nieudane", it) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Log.i(TAG, "onNewIntent")
        pendingDeepLink.value = resolveDeepLink(intent)
    }

    private fun resolveDeepLink(intent: Intent?): String? {
        LocalNotificationSink.dismissOpened(this, intent)
        val link = resolveDeepLinkInner(intent)
        Log.i(TAG, if (link == null) "Zwykłe otwarcie" else "Otwarcie z odnośnika")
        return link
    }

    private fun resolveDeepLinkInner(intent: Intent?): String? {
        intent ?: return null
        val data = intent.dataString
        val fromNotif = intent.getStringExtra(LocalNotificationSink.EXTRA_DEEP_LINK)
        if (!fromNotif.isNullOrBlank()) {
            if (fromNotif.startsWith("http://") || fromNotif.startsWith("https://")) {
                // ElektronActivity jest eksportowana — link z intentu mógł podać dowolna aplikacja.
                // Otwieramy tylko strony szkoły (dawniej: każdy adres).
                if (SafeUrls.isSchoolUrl(fromNotif)) SafeUrls.open(this, fromNotif)
                return null
            }
            return fromNotif
        }
        // Lekcja z widżetu lub powiadomienia: cel z extras albo z data URI (błędne dane -
        // zwykłe otwarcie aplikacji).
        val lessonExtra = intent.getStringExtra(LessonLinks.EXTRA_LESSON)
        if (lessonExtra != null || data?.startsWith("elektron://") == true) {
            val r = LessonLinks.resolveIntent(lessonExtra, data, AppClock.today())
            Log.i(TAG, "Lekcja: źródło=${r.source}, ${r.reason}")
            r.target?.let { return LessonLinks.navigationLink(it, intent.action) }
        }
        return when (intent.getStringExtra("elektron_shortcut")) {
            "substitutions" -> "substitutions"
            "announcements" -> "announcements"
            "timetable" -> "timetable"
            "transit" -> "transit" // skrót tylko z włączoną zakładką Przejazdy
            "dashboard" -> "dashboard" // widżety i skrót
            else -> null
        }
    }

    private companion object {
        const val TAG = "ElektronActivity"
    }
}
