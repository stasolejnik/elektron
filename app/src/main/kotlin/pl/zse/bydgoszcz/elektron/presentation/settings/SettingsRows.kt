package pl.zse.bydgoszcz.elektron.presentation.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.toggleable

import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import androidx.compose.ui.semantics.Role
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.FlowRow
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSwitch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSlider
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp


// Wspólne wiersze Ustawień: przełącznik, akcja, linia, stan zgody na powiadomienia.

@Composable
internal fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Etykieta wiersza z opcjonalnym opisem pod spodem (zamiast długich stopek pod sekcją). */
@Composable
internal fun RowLabel(label: String, supporting: String?, color: Color, modifier: Modifier, badge: String? = null) {
    Column(modifier) {
        if (badge == null) Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
            // Przy największych literach plakietka maleje, zamiast dzielić słowo na dwie linie.
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1,
                autoSize = remember { TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp) },
                modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        supporting?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, supporting: String? = null, badge: String? = null,
    onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange))
            // Obszar dotyku co najmniej 52 dp (dawniej ok. 44 dp: 32 dp przełącznika + marginesy).
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        RowLabel(label, supporting,
            if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            Modifier.weight(1f).padding(end = 12.dp), badge)
        ElektronSwitch(
            checked = checked, onCheckedChange = null, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedBorderColor = Color.Transparent,
                uncheckedBorderColor = Color.Transparent,
                // outline, nie outlineVariant: wyłączony przełącznik był prawie niewidoczny na białej karcie.
                uncheckedTrackColor = MaterialTheme.colorScheme.outline,
                uncheckedThumbColor = Color.White
            )
        )
    }
}

/**
 * Suwak 0-100% co 5. [live] - zmianę widać już w trakcie przesuwania; inaczej zapis dopiero po puszczeniu (np. widżety
 * nie odświeżają się wtedy przy każdym ruchu palca).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PercentRow(
    label: String, percent: Int, description: String, enabled: Boolean = true, supporting: String? = null, live: Boolean = false,
    onChange: (Int) -> Unit
) {
    var shown by remember { mutableFloatStateOf(percent.toFloat()) }
    var moving by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    // Zapisy wracają z ustawień z opóźnieniem: w trakcie ruchu i tuż po nim uchwyt słucha palca, a potem zapisanej wartości.
    LaunchedEffect(percent, moving) {
        if (moving) return@LaunchedEffect
        if (settling) { delay(600); settling = false }
        shown = percent.toFloat()
    }
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        // Procent po prawej; przy bardzo dużych literach przechodzi pod nazwę.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, color = color)
            Text("${shown.roundToInt()}%", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        supporting?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    val slider = remember { SliderState(shown, 0, 0f..100f) }
    // Odczyt przy składaniu, nie dopiero w SideEffect: inaczej zmiana wartości nie przesuwała uchwytu.
    val value = shown
    SideEffect { if (slider.value != value) slider.value = value }
    ElektronSlider(
        state = slider,
        onValueChange = {
            val step = (it / 5f).roundToInt() * 5f
            moving = true; settling = true
            if (step != shown) { shown = step; if (live) onChange(step.roundToInt()) }
        },
        onValueChangeFinished = { moving = false; if (!live) onChange(shown.roundToInt()) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = description }
    )
}

/**
 * Wiersz-akcja. Przejście dalej (strzałka) ma zwykły kolor tekstu, czynność - kolor akcentu,
 * nieodwracalna - czerwony; link do strony - ikona otwarcia na końcu.
 */
@Composable
internal fun ActionRow(
    label: String,
    destructive: Boolean = false,
    trailingIcon: Boolean = false,
    trailingChevron: Boolean = false,
    supporting: String? = null,
    leading: ImageVector? = null,
    action: ImageVector? = null,
    clickLabel: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().pressable(enabled = enabled, onClickLabel = clickLabel, onClick = onClick)
            .heightIn(min = if (leading != null || action != null) 60.dp else 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = when {
            !enabled -> colors.onSurfaceVariant
            destructive -> colors.error
            trailingChevron || trailingIcon || action != null -> colors.onSurface
            else -> colors.primary
        }
        leading?.let {
            Icon(it, null, tint = if (destructive) color else colors.onSurfaceVariant,
                modifier = Modifier.padding(end = 14.dp).size(22.dp))
        }
        RowLabel(label, supporting, color, Modifier.weight(1f).padding(end = 8.dp))
        action?.let {
            val background = if (enabled) colors.primaryContainer else colors.surfaceVariant
            Box(Modifier.size(32.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
                Icon(it, null, tint = if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.size(22.dp))
            }
        }
        if (trailingIcon) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        if (trailingChevron) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun SystemNotificationStatus() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (!allowed) {
        Text("Android blokuje powiadomienia eLektronu. Zmiana opcji poniżej nie odblokuje ich w systemie.",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        // Z zapasowym ekranem aplikacji - bez awarii na systemach bez ustawień powiadomień.
        ActionRow("Otwórz ustawienia powiadomień", trailingIcon = true) { openNotificationSettings(context) }
        RowDivider()
    }
}
