package pl.zse.bydgoszcz.elektron.presentation.setup

import pl.zse.bydgoszcz.elektron.presentation.common.hint
import pl.zse.bydgoszcz.elektron.presentation.common.PagingButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.R
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronCard
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton

@Composable
fun SetupScreen(viewModel: SetupViewModel = hiltViewModel()) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val changedFrom by viewModel.changedFrom.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        // Nagłówek też się przewija. W poziomie i przy dużej czcionce zajmował
        // nieraz całą wysokość ekranu, zostawiając liście klas zero miejsca.
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(24.dp))
                    Image(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("eLektron", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
                    Spacer(Modifier.height(8.dp))
                    Text(
                        changedFrom?.let { old ->
                            "Szkoła zmieniła listę klas. Wybierz swoją ponownie" +
                                (if (old.isNotBlank()) " (wcześniej: $old)." else ".") + " Grupy i notatki zostają."
                        } ?: "Witaj! Wybierz swoją klasę.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
            when {
                loading && classes.isEmpty() -> item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text("Pobieram listę klas…", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                classes.isEmpty() -> item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (error != null) {
                            Text("Nie udało się pobrać listy klas.", color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center)
                            Text(error.orEmpty(), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("Brak klas do wyświetlenia.", style = MaterialTheme.typography.bodyLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                        ElektronButton(onClick = viewModel::refresh) { Text("Spróbuj ponownie") }
                    }
                }
                else -> {
                    // Lista odświeża się sama po otwarciu; przycisk tylko wtedy, gdy się to nie udało.
                    if (error != null) item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Nie udało się odświeżyć listy klas. Wyświetlam zapisaną listę.",
                                color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            PagingButton("Spróbuj ponownie", retry = true, onClick = viewModel::refresh)
                        }
                    }
                    items(classes, key = { it.id }) { c ->
                        ElektronCard(onClick = { viewModel.selectClass(c.id) }) {
                            Text(c.fullName, Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            item {
                hint("Klasę możesz zmienić w każdej chwili w Ustawieniach.")?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
