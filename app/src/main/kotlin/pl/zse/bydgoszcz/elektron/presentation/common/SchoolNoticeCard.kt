package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/**
 * Informacja szkoły ze strony zastępstw (np. o oddawaniu krwi). Zawsze w całości, z obrazkami - bez zwijania.
 * Zwykły tekst do zaznaczenia (linki i numery bez specjalnej obsługi). Długie słowa bez spacji łamane są
 * w środku, zamiast wychodzić poza kartę. Obrazki ze strony szkoły (np. skrócony plan zajęć) pod tekstem;
 * dotknięcie otwiera obrazek w pełnym rozmiarze.
 */
@Composable
fun SchoolNoticeCard(notice: SchoolNotice,
    modifier: Modifier = Modifier, compact: Boolean = false, title: String = "Informacja szkoły") {
    val text = notice.displayText
    val context = LocalContext.current
    val onColor = MaterialTheme.colorScheme.onSecondaryContainer
    ElektronCard(modifier = modifier, containerColor = MaterialTheme.colorScheme.secondaryContainer) {
        // Ikona w wierszu tytułu, treść na całą szerokość karty (dawniej wcięta pod ikoną i większa).
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (compact) 12.dp else 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Campaign, contentDescription = null, tint = onColor, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = onColor, modifier = Modifier.semantics { heading() })
            }
            if (text.isNotBlank()) SelectionContainer {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph),
                    color = onColor,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            notice.images.forEach { url ->
                val failed = remember(url) { mutableStateOf(false) }
                coil3.compose.AsyncImage(
                    model = url,
                    onError = { failed.value = true },
                    onSuccess = { failed.value = false },
                    contentDescription = "Obrazek z informacji szkoły. Otwórz w pełnym rozmiarze",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { SafeUrls.open(context, url) }
                )
                if (failed.value) Text("Nie udało się pobrać obrazka. Otwórz w przeglądarce",
                    style = MaterialTheme.typography.bodyMedium, color = onColor,
                    modifier = Modifier.clickable { SafeUrls.open(context, url) }.padding(vertical = 10.dp))
            }
        }
    }
}
