package app.phrases.daily

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** "Minhas frases": escrever, editar e apagar as frases próprias e escolher como entram na rotação. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomQuotesScreen(
    preferences: Preferences,
    quotes: QuotesRepository,
    onPremium: () -> Unit,
    onChanged: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<CustomQuotes?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<CustomQuote?>(null) }
    var text by remember { mutableStateOf("") }
    val free = preferences.options.filter { !it.locked }
    var category by remember { mutableStateOf(free.firstOrNull()?.id ?: "MOTIVACAO") }

    suspend fun reload() {
        val result = quotes.loadCustom()
        data = result.custom ?: data
        notice = result.error
    }
    LaunchedEffect(Unit) { reload() }

    val current = data
    val maxLength = current?.maxLength ?: 280
    val atLimit = current != null && current.items.size >= current.limit && editing == null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Minhas frases", style = MaterialTheme.typography.headlineLarge)
            TextButton(onClick = onBack) { Text("Voltar") }
        }
        Text("Escreva frases, lembretes e metas suas. Só você vê, e elas chegam como as outras.")

        Text("Como aparecem", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CustomMode.MIXED to "Misturadas", CustomMode.ONLY_MINE to "Só as minhas").forEach { (mode, label) ->
                FilterChip(
                    selected = preferences.customMode == mode,
                    onClick = {
                        scope.launch {
                            val failure = quotes.saveCustomMode(preferences, mode)
                            notice = failure
                            if (failure == null) onChanged()
                        }
                    },
                    label = { Text(label) },
                )
            }
        }

        if (current != null) {
            Text("${current.items.size} de ${current.limit} frases", style = MaterialTheme.typography.labelLarge)
        }
        if (atLimit && current?.premium == false) {
            Text("Você chegou ao limite grátis. O Premium libera muito mais.")
            Button(onClick = onPremium, modifier = Modifier.fillMaxWidth()) { Text("Conhecer o Premium") }
        } else {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(maxLength) },
                label = { Text(if (editing == null) "Nova frase" else "Editando a frase") },
                supportingText = { Text("${text.length}/$maxLength") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Text("Categoria (só um rótulo)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                free.forEach { option ->
                    FilterChip(selected = category == option.id, onClick = { category = option.id }, label = { Text(option.name) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        val target = editing
                        val failure = if (target == null) quotes.addCustom(text, category, maxLength)
                        else quotes.updateCustom(target.id, text, category, maxLength)
                        notice = failure
                        if (failure == null) {
                            text = ""
                            editing = null
                            reload()
                            onChanged()
                        }
                    }
                }) { Text(if (editing == null) "Adicionar" else "Salvar") }
                if (editing != null) {
                    OutlinedButton(onClick = { editing = null; text = "" }) { Text("Cancelar") }
                }
            }
        }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        current?.items?.forEach { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(preferences.categoryName(item.category), style = MaterialTheme.typography.labelMedium)
                    Text(item.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editing = item; text = item.text; category = item.category }) { Text("Editar") }
                        TextButton(onClick = {
                            scope.launch {
                                val failure = quotes.deleteCustom(item.id)
                                notice = failure
                                if (failure == null) {
                                    if (editing?.id == item.id) { editing = null; text = "" }
                                    reload()
                                    onChanged()
                                }
                            }
                        }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}
