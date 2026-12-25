package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassControl
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

@Composable
internal fun SearchField(query: String, hint: String, modifier: Modifier = Modifier, enabled: Boolean = true, onQuery: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val glass = LocalGlass.current
    val shape = if (glass == null) RoundedCornerShape(12.dp) else CircleShape
    val container = if (glass == null) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
    TextField(
        value = query, enabled = enabled,
        onValueChange = onQuery,
        // Podpowiedź przy największych literach maleje, zamiast się urywać ("Szukaj w ogłosz…").
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = rememberTitleSize(LocalTextStyle.current)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(enabled = enabled, onClick = { onQuery(""); focus.clearFocus() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Wyczyść wyszukiwanie")
                }
            }
        },
        singleLine = true,
        shape = shape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container,
            unfocusedContainerColor = container,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = modifier.fillMaxWidth().padding(bottom = 4.dp).then(if (glass == null) Modifier else Modifier.glassControl(glass, shape, flat = glass.fill))
    )
}

/**
 * Czy klawiatura zostawia tak mało miejsca (telefon w poziomie, bardzo duże litery), że przy wyszukiwaniu widać tylko pole
 * i wyniki. Tytuł i zakładki, które wypychały pole pod klawiaturę albo je ściskały, wracają po jej schowaniu.
 */
@Composable
internal fun crampedByKeyboard(): Boolean {
    val keyboard = WindowInsets.ime
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    // Wysokość klawiatury zmienia się w każdej klatce jej ruchu, a ekran składa się ponownie dopiero po zmianie wyniku.
    val cramped by remember(keyboard, window, density) {
        derivedStateOf {
            val covered = keyboard.getBottom(density)
            covered > 0 && (window.containerSize.height - covered) / density.density / density.fontScale < 260f
        }
    }
    return cramped
}
