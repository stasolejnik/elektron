package pl.zse.bydgoszcz.elektron.presentation.settings


import pl.zse.bydgoszcz.elektron.presentation.common.hint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import android.os.SystemClock
import androidx.compose.foundation.layout.width
import pl.zse.bydgoszcz.elektron.crash.openContactEmail
import androidx.compose.foundation.layout.Box
import pl.zse.bydgoszcz.elektron.presentation.common.UpdateActions
import pl.zse.bydgoszcz.elektron.crash.CrashReport
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import pl.zse.bydgoszcz.elektron.presentation.common.DialogText
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.BuildConfig
import pl.zse.bydgoszcz.elektron.R
import pl.zse.bydgoszcz.elektron.presentation.common.GroupedSection
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import pl.zse.bydgoszcz.elektron.domain.model.UpdateChannel
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import pl.zse.bydgoszcz.elektron.presentation.common.Changelog
import pl.zse.bydgoszcz.elektron.presentation.common.ChangelogDialog
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTour
import pl.zse.bydgoszcz.elektron.presentation.common.OpenAndroidDialog
import pl.zse.bydgoszcz.elektron.presentation.common.OpenAndroidNotice
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton


// Sekcje stron kategorii: aktualizacje, dane, o aplikacji, tryb dewelopera.

@Composable
internal fun UpdatesSection(state: SettingsViewModel.State, viewModel: SettingsViewModel) {
    val updateStatus by viewModel.updateStatus.collectAsStateWithLifecycle()
    var choosingChannel by rememberSaveable { mutableStateOf(false) }
    GroupedSection("Aktualizacje", icon = Icons.Outlined.SystemUpdate,
        footer = if (state.updateChannel == UpdateChannel.BETA)
            "Bety mogą zawierać błędy. Dostaniesz też wydania stabilne."
        else null) {
        ValueRow("Kanał", state.updateChannel.label) { choosingChannel = true }
        RowDivider()
        ActionRow("Sprawdź aktualizacje", action = Icons.Outlined.Refresh, enabled = updateStatus != SettingsViewModel.UpdateStatus.Checking) { viewModel.checkForUpdates() }
        when (val st = updateStatus) {
            SettingsViewModel.UpdateStatus.Idle -> Unit
            SettingsViewModel.UpdateStatus.Checking -> UpdateNote("Sprawdzam…")
            SettingsViewModel.UpdateStatus.UpToDate -> UpdateNote("Masz najnowszą wersję (${BuildConfig.VERSION_NAME}).")
            is SettingsViewModel.UpdateStatus.Failed -> UpdateNote(st.message)
            is SettingsViewModel.UpdateStatus.Available -> {
                UpdateNote("Dostępna wersja ${st.update.versionName}.")
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    UpdateActions(st.update, onLater = null)
                }
            }
        }
    }
    if (choosingChannel) {
        ChoiceDialog("Kanał aktualizacji",
            listOf(UpdateChannel.STABLE to "Stabilne (zalecane)", UpdateChannel.BETA to "Beta - wersje testowe i stabilne"),
            state.updateChannel,
            onSelect = { viewModel.setUpdateChannel(it); choosingChannel = false },
            onDismiss = { choosingChannel = false })
    }
}

@Composable
internal fun DataSection(viewModel: SettingsViewModel) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmErase by rememberSaveable { mutableStateOf(false) }
    val erase by viewModel.erase.collectAsStateWithLifecycle()
    GroupedSection("Dane", icon = Icons.Outlined.Storage) {
        ActionRow("Wyczyść dane podręczne", leading = Icons.Outlined.CleaningServices, destructive = true,
            supporting = "Zachowasz klasę, grupy, notatki i ustawienia.") { confirmReset = true }
        RowDivider()
        ActionRow("Usuń wszystkie dane", leading = Icons.Outlined.DeleteOutline, destructive = true, enabled = erase != SettingsViewModel.Erase.Running,
            supporting = if (erase == SettingsViewModel.Erase.Running) "Usuwam…"
                else "Aplikacja jak po instalacji: znikną też klasa, grupy, notatki, ulubione i ustawienia.") { confirmErase = true }
    }
    if (confirmReset) {
        ElektronDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Wyczyścić dane podręczne?") },
            text = { DialogText("Lokalna kopia planu, zastępstw i ogłoszeń zostanie usunięta i pobrana od nowa ze strony szkoły.") },
            confirmButton = {
                ElektronTextButton(onClick = { viewModel.resetCache(); confirmReset = false }, destructive = true) { Text("Wyczyść") }
            },
            dismissButton = { ElektronTextButton(onClick = { confirmReset = false }) { Text("Anuluj") } }
        )
    }
    if (confirmErase) {
        ElektronDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Usunąć wszystkie dane?") },
            text = {
                DialogText("eLektron wróci do stanu jak po instalacji. Znikną: klasa i grupy, notatki do lekcji, ulubione ogłoszenia, " +
                    "przystanki w Przejazdach, wygląd i wszystkie ustawienia oraz zapisany plan, zastępstwa i ogłoszenia. " +
                    "Tego nie da się cofnąć.\n\nAplikacja się zamknie - po ponownym otwarciu zaczniesz od wyboru klasy, a zgody " +
                    "(np. na powiadomienia) trzeba będzie dać od nowa. Widżety na ekranie głównym zostaną i pokażą dane po wyborze klasy.")
            },
            confirmButton = {
                ElektronTextButton(onClick = { confirmErase = false; viewModel.eraseAllData() }, destructive = true) { Text("Usuń wszystko") }
            },
            dismissButton = { ElektronTextButton(onClick = { confirmErase = false }) { Text("Anuluj") } }
        )
    }
    if (erase == SettingsViewModel.Erase.Failed) {
        ElektronDialog(
            onDismissRequest = viewModel::dismissEraseError,
            title = { Text("Nie udało się usunąć danych") },
            text = { DialogText("System nie pozwolił usunąć danych aplikacji. Usuń je w ustawieniach telefonu: " +
                "Aplikacje → eLektron → Pamięć → Wyczyść dane.") },
            confirmButton = { ElektronTextButton(onClick = viewModel::dismissEraseError) { Text("OK") } }
        )
    }
}

@Composable
internal fun AboutSection(viewModel: SettingsViewModel, devMode: Boolean, showToast: (String) -> Unit) {
    val ctx = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    var logoTaps by remember { mutableIntStateOf(0) }
    var lastLogoTap by remember { mutableLongStateOf(0L) }
    val onLogoTap: () -> Unit = {
        val t = SystemClock.uptimeMillis()
        logoTaps = if (t - lastLogoTap < 700) logoTaps + 1 else 1
        lastLogoTap = t
        if (!devMode && logoTaps >= 5) {
            viewModel.setDevMode(true)
            logoTaps = 0
            showToast("Tryb dewelopera włączony.")
        }
    }
    var showRecommend by rememberSaveable { mutableStateOf(false) }
    if (showRecommend) RecommendDialog(onDismiss = { showRecommend = false })
    val tour = LocalTour.current
    GroupedSection("O aplikacji", icon = Icons.Outlined.Info) {
        Column(
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = "Logo eLektron",
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onLogoTap
                    )
            )
            Spacer(Modifier.height(10.dp))
            Text("eLektron", style = MaterialTheme.typography.titleLarge)
            Text("Wersja ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(aboutText(linkColor),
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center)
        RowDivider()
        ActionRow("Poleć aplikację", leading = Icons.Outlined.QrCode, supporting = hint("Kod QR lub link"), trailingChevron = true) { showRecommend = true }
        RowDivider()
        if (tour != null) {
            ActionRow("Przewodnik po aplikacji", leading = Icons.Outlined.Explore, trailingChevron = true) { tour.start() }
            RowDivider()
        }
        // Raport z logami: kopiowanie, e-mail do dewelopera albo zgłoszenie na GitHubie.
        ActionRow("Zgłoś problem", leading = Icons.Outlined.BugReport, trailingChevron = true) { viewModel.openFeedback() }
        RowDivider()
        ActionRow("Napisz do autora", leading = Icons.Outlined.Mail, supporting = CrashReport.CONTACT_EMAIL, trailingIcon = true) {
            if (!openContactEmail(ctx)) SafeUrls.open(ctx, REPO_URL)
        }
        RowDivider()
        ActionRow("Kod źródłowy na GitHubie", leading = Icons.Outlined.Code, trailingIcon = true) { SafeUrls.open(ctx, REPO_URL) }
        RowDivider()
        ActionRow("Polityka prywatności", leading = Icons.Outlined.PrivacyTip, trailingIcon = true) { SafeUrls.open(ctx, PRIVACY_URL) }
        RowDivider()
        // Licencja: plakietka GPLv3 (dotknięcie otwiera tekst licencji).
        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(R.drawable.gpl_v3),
                contentDescription = "Licencja GNU GPL w wersji 3 lub nowszej - otwórz tekst licencji",
                modifier = Modifier.width(112.dp).pressable { SafeUrls.open(ctx, LICENSE_URL) }
            )
        }
    }
}

@Composable
internal fun DevSection(viewModel: SettingsViewModel) {
    var confirmCrash by rememberSaveable { mutableStateOf(false) }
    if (confirmCrash) {
        ElektronDialog(
            onDismissRequest = { confirmCrash = false },
            title = { Text("Symulować awarię?") },
            text = { DialogText("Aplikacja zamknie się z błędem. Po ponownym uruchomieniu pojawi się okno raportu (kopiowanie logów, e-mail, GitHub).") },
            confirmButton = { ElektronTextButton(onClick = { confirmCrash = false; viewModel.devCrash() }) { Text("Zamknij z błędem") } },
            dismissButton = { ElektronTextButton(onClick = { confirmCrash = false }) { Text("Anuluj") } }
        )
    }
    // Podgląd "Co nowego": to samo okno, które zobaczy ktoś aktualizujący z poprzedniej wersji (bez zmiany zapisu).
    var showUnreleased by rememberSaveable { mutableStateOf(false) }
    if (showUnreleased && Changelog.unreleased.isNotEmpty()) {
        ChangelogDialog(listOf(Changelog.Entry(0, "Niewydane", Changelog.unreleased))) { showUnreleased = false }
    }
    var showChangelog by rememberSaveable { mutableStateOf(false) }
    if (showChangelog) {
        val code = BuildConfig.VERSION_CODE
        val entries = Changelog.newerThan(code - 1, BuildConfig.VERSION_NAME)
            .ifEmpty { Changelog.entries.take(1) }
        ChangelogDialog(entries) { showChangelog = false }
    }
    // Komunikat o weryfikacji deweloperów Androida: podgląd od razu albo symulacja pierwszego otwarcia.
    var showOpenAndroid by rememberSaveable { mutableStateOf(false) }
    if (showOpenAndroid) OpenAndroidDialog { showOpenAndroid = false }
    val devContext = LocalContext.current
    var openAndroidSimulated by rememberSaveable { mutableStateOf(false) }
    val devDialog by viewModel.devDialog.collectAsStateWithLifecycle()
    DevSimulationDialogs(devDialog,
        onSubstitution = viewModel::devSimulateSubstitution,
        onAnnouncement = viewModel::devSimulateAnnouncement,
        onCustomSubstitution = { viewModel.devDialog.value = SettingsViewModel.DevDialog.CustomSubstitution },
        onCustomAnnouncement = { viewModel.devDialog.value = SettingsViewModel.DevDialog.CustomAnnouncement },
        onDismiss = { viewModel.devDialog.value = null })
    val offset by viewModel.simulatedOffset.collectAsStateWithLifecycle()
    GroupedSection(
        "Tryb dewelopera",
        icon = Icons.Outlined.Code,
        footer = hint("Symulacje są lokalne. Synchronizacja usuwa testowe wpisy. " +
            "Przypomnienia i synchronizacja działają według rzeczywistego czasu.")
    ) {
        DevTimeRows(offset, onSimulate = viewModel::simulateTime, onReset = viewModel::resetSimulatedTime)
        RowDivider()
        ActionRow("Symuluj zastępstwo…", trailingChevron = true) { viewModel.devOpenSubstitution() }
        RowDivider()
        ActionRow("Symuluj ogłoszenie…", trailingChevron = true) { viewModel.devOpenAnnouncement() }
        RowDivider()
        ActionRow("Usuń symulacje", leading = Icons.Outlined.DeleteOutline, destructive = true) { viewModel.devClearSimulations() }
        RowDivider()
        if (Changelog.unreleased.isNotEmpty()) {
            ActionRow("Podgląd „Co nowego” - niewydane", action = Icons.Outlined.Visibility) { showUnreleased = true }
            RowDivider()
        }
        ActionRow("Podgląd „Co nowego”", action = Icons.Outlined.Visibility) { showChangelog = true }
        RowDivider()
        ActionRow("Podgląd komunikatu o Androidzie", action = Icons.Outlined.Visibility) { showOpenAndroid = true }
        RowDivider()
        ActionRow(if (openAndroidSimulated) "Komunikat o Androidzie przy następnym otwarciu" else "Symuluj komunikat o Androidzie") {
            OpenAndroidNotice.simulate(devContext)
            openAndroidSimulated = true
        }
        RowDivider()
        ActionRow("Odśwież widżety", action = Icons.Outlined.Refresh) { viewModel.devRefreshWidgets() }
        RowDivider()
        val shortText by viewModel.shortTextEverywhere.collectAsStateWithLifecycle()
        SwitchRow("Krótki czas w kapsule na każdym telefonie", shortText,
            supporting = hint("Android 16: odliczanie jako krótki tekst (jak na realme/OPPO/OnePlus/Xiaomi) zamiast chronometru"),
            onChange = viewModel::setShortTextEverywhere)
        RowDivider()
        ActionRow("Raport błędu (bez awarii)", action = Icons.Outlined.BugReport) { viewModel.openFeedback() }
        RowDivider()
        ActionRow("Symuluj awarię aplikacji", destructive = true) { confirmCrash = true }
        RowDivider()
        ActionRow("Wyłącz tryb dewelopera", action = Icons.Outlined.PowerSettingsNew) { viewModel.setDevMode(false) }
    }
}

internal fun aboutText(linkColor: Color): AnnotatedString =
    buildAnnotatedString {
        append("Nieoficjalny odpowiednik aplikacji ")
        link("Atom", "https://github.com/kacpergorka/atom", linkColor)
        append(" autorstwa ")
        link("Kacpra Górki", "https://github.com/kacpergorka", linkColor)
        append(", przeznaczony na Androida. Projekt niezależny, niepowiązany z ZSE w Bydgoszczy ani z firmą VULCAN. ")
        append("Kod aplikacji napisało bezduszne AI, głównie Claude (Anthropic) i ChatGPT (OpenAI).")
    }

internal fun AnnotatedString.Builder.link(text: String, url: String, color: Color) {
    val start = length
    append(text)
    addStyle(SpanStyle(color = color, textDecoration = TextDecoration.Underline), start, length)
    addLink(LinkAnnotation.Url(url), start, length)
}

@Composable
internal fun UpdateNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
}
