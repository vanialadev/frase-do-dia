package app.phrases.daily

import android.app.TimePickerDialog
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val periodNames = listOf("MORNING" to "Manhã", "AFTERNOON" to "Tarde", "NIGHT" to "Noite")

/** "Quantas mensagens e quando": aparece no primeiro acesso e em Ajustes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(preferences: Preferences, quotes: QuotesRepository, onPremium: () -> Unit, onSaved: () -> Unit) {
    var perDay by remember { mutableStateOf(preferences.perDay) }
    var periods by remember { mutableStateOf(preferences.periods.toSet()) }
    var categories by remember { mutableStateOf(preferences.categories.toSet()) }
    var custom by remember { mutableStateOf(preferences.times.isNotEmpty()) }
    var times by remember { mutableStateOf(preferences.times) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Um horário por mensagem; os novos começam de hora em hora a partir das 8h.
    val filled = List(perDay) { times.getOrElse(it) { _ -> "%02d:00".format(8 + it) } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Suas mensagens", style = MaterialTheme.typography.headlineLarge)
        Text("Quantas por dia?", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(onClick = { perDay-- }, enabled = perDay > 1) { Text("−") }
            Text("$perDay", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = { perDay++ }, enabled = perDay < preferences.limit) { Text("+") }
        }
        if (!preferences.premium) {
            TextButton(onClick = onPremium) { Text("Grátis até ${preferences.limit}. No Premium, até 10.") }
        }

        Text("Quando?", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            periodNames.forEach { (id, name) ->
                FilterChip(
                    selected = id in periods,
                    onClick = { periods = if (id in periods) periods - id else periods + id },
                    label = { Text(name) },
                )
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (preferences.premium) "Escolher horários" else "Escolher horários 🔒")
            Switch(checked = custom, onCheckedChange = { if (preferences.premium) custom = it else onPremium() })
        }
        if (custom) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filled.forEachIndexed { index, time ->
                    OutlinedButton(onClick = {
                        val (hour, minute) = time.split(":").map { it.toInt() }
                        TimePickerDialog(context, { _, h, m ->
                            times = filled.toMutableList().also { it[index] = "%02d:%02d".format(h, m) }
                        }, hour, minute, true).show()
                    }) { Text(time) }
                }
            }
        }

        Text("Sobre o quê? (nenhum marcado = todos)", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            preferences.options.forEach { option ->
                FilterChip(
                    selected = option.id in categories,
                    onClick = {
                        if (option.locked) onPremium()
                        else categories = if (option.id in categories) categories - option.id else categories + option.id
                    },
                    label = { Text(if (option.locked) "${option.name} 🔒" else option.name) },
                )
            }
        }

        notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    notice = quotes.save(perDay, periods.toList(), if (custom) filled else emptyList(), categories.toList(), preferences.customMode)
                    if (notice == null) onSaved()
                }
            },
        ) { Text("Salvar") }
    }
}
