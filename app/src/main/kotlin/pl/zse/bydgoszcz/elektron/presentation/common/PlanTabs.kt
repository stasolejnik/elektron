package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/** Obie etykiety pozostają w jednym wierszu również przy powiększonej czcionce. */
@Composable
internal fun PlanModeSwitch(week: Boolean, onSelect: (Boolean) -> Unit, modifier: Modifier) {
    PlanTabs(listOf("Dzień", "Tydzień"), if (week) 1 else 0, { onSelect(it == 1) }, modifier)
}

@Composable
internal fun PlanTabs(labels: List<String>, index: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    LocalGlass.current?.let { glass ->
        GlassSegments(glass, labels, index, onSelect, modifier, Role.Tab)
        return
    }
    val colors = MaterialTheme.colorScheme
    val font = MaterialTheme.typography.labelLarge
    val textSize = rememberSameTextSize(labels, font)
    Row(modifier.selectableGroup().background(colors.surfaceContainerHighest, MaterialTheme.shapes.large)) {
        labels.forEachIndexed { option, title ->
            val selected = option == index
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(option) })
                    .padding(4.dp)
                    .then(if (selected) Modifier.background(colors.primary, MaterialTheme.shapes.medium) else Modifier)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(title,
                    style = font, maxLines = 1, autoSize = textSize,
                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
}
