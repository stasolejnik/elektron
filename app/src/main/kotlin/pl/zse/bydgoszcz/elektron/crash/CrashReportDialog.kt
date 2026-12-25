package pl.zse.bydgoszcz.elektron.crash

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pl.zse.bydgoszcz.elektron.presentation.common.rememberCopyText
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronWindowSurface
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronOutlinedButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton

/** Okno po awarii aplikacji (raport z poprzedniego uruchomienia). */
@Composable
fun CrashReportDialog(report: String, onDismiss: () -> Unit) {
    ReportDialog(
        title = "Aplikacja nieoczekiwanie się zamknęła",
        intro = "Wyślij raport - pomoże naprawić ten błąd. Napisz w wiadomości, co działo się tuż przed awarią.",
        contents = "wersję aplikacji, model telefonu, opis błędu i ostatnie logi aplikacji",
        report = report,
        issueUrl = remember(report) { CrashReport.issueUrl(report) },
        onDismiss = onDismiss
    )
}

/**
 * Raport z surowymi logami do skopiowania, wysłania e-mailem na adres dewelopera albo
 * zgłoszenia na GitHubie. Wspólny dla awarii i "Zgłoś problem" w Ustawieniach.
 */
@Composable
fun ReportDialog(
    title: String,
    intro: String,
    /** Co jest w raporcie: "Raport zawiera [contents] - bez danych osobowych". */
    contents: String,
    report: String,
    issueUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val copyText = rememberCopyText()
    var info by remember { mutableStateOf<String?>(null) }
    val copy = {
        copyText(report)
        info = "Skopiowano raport do schowka."
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ElektronWindowSurface(Modifier.fillMaxWidth(0.94f)) {
            // Całe okno przewijane - na małym ekranie / w poziomie przyciski nie mogą uciec poza ekran.
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(12.dp))
                Text(intro, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                // Surowy raport: przewijany, do zaznaczenia i skopiowania.
                Box(
                    Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    SelectionContainer {
                        Text(
                            report,
                            modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState()),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            softWrap = false
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    info ?: "Raport zawiera $contents - bez danych osobowych. Nic nie zostanie wysłane bez Twojej zgody. " +
                        "Przy zgłoszeniu e-mailem raport kopiuje się do schowka - wklej go w treści " +
                        "wiadomości. Zgłoszenie na GitHubie jest publiczne.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Raport do schowka, a w wiadomości prośba o wklejenie - pełne logi w treści
                    // e-maila (mailto / EXTRA_TEXT) programy pocztowe ucinały.
                    ElektronButton(
                        onClick = {
                            copy()
                            if (openEmail(context, CrashReport.emailSubject(report))) onDismiss()
                            else info = "Brak aplikacji pocztowej - raport skopiowano. Wyślij go na ${CrashReport.CONTACT_EMAIL}."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Zgłoś przez e-mail") }
                    ElektronOutlinedButton(
                        onClick = { if (openUrl(context, issueUrl)) onDismiss() else info = "Nie udało się otworzyć przeglądarki." },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Zgłoś na GitHubie") }
                    ElektronOutlinedButton(onClick = copy, modifier = Modifier.fillMaxWidth()) { Text("Kopiuj logi") }
                    ElektronTextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Zamknij") }
                }
            }
        }
    }
}

/** Treść e-maila ze zgłoszeniem - raport jest w schowku (skopiowany przed otwarciem poczty). */
internal const val EMAIL_BODY =
    "Opisz, co się stało i co działo się tuż przed tym:\n\n\n\n" +
        "--- Raport techniczny ---\n" +
        "Logi aplikacji zostały automatycznie skopiowane do schowka - wklej je tutaj (przytrzymaj palec i wybierz Wklej).\n"

/** Nowa wiadomość do dewelopera: adres, temat i prośba o wklejenie raportu ze schowka. */
fun openEmail(context: Context, subject: String): Boolean {
    val body = EMAIL_BODY
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(CrashReport.mailtoUri(subject, body)))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(CrashReport.CONTACT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return openExternal(context, intent)
}

/** Pusta wiadomość do dewelopera (adres kontaktowy w "O aplikacji"). */
fun openContactEmail(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${CrashReport.CONTACT_EMAIL}?subject=${Uri.encode("eLektron")}"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(CrashReport.CONTACT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "eLektron")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return openExternal(context, intent)
}

private fun openUrl(context: Context, url: String): Boolean =
    pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls.open(context, url)

private fun openExternal(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
