package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Tekst i rozmiar zostają na miejscu podczas doładowania. Zmienia się tylko ikona. */
@Composable
internal fun PagingButton(
    label: String, loading: Boolean = false, enabled: Boolean = true,
    earlier: Boolean = false, retry: Boolean = false, onClick: () -> Unit
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FilledTonalButton(
            onClick = onClick, enabled = enabled && !loading,
            modifier = Modifier.semantics {
                if (loading) stateDescription = "Wczytywanie"
            },
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(when {
                    retry -> Icons.Outlined.Refresh
                    earlier -> Icons.Outlined.ExpandLess
                    else -> Icons.Outlined.ExpandMore
                }, null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(7.dp))
            Text(label, textAlign = TextAlign.Center)
        }
    }
}
