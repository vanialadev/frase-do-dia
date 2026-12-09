package app.phrases.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun TodayScreen(home: Home, quotes: QuotesRepository, onToggle: (Quote) -> Unit) {
    val today = Today.of(home.plan, Moment.now())
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Frase do Dia", style = MaterialTheme.typography.headlineLarge) }
        home.streak?.takeIf { it.current > 0 }?.let { streak -> item { StreakCard(streak) } }
        items(today.messages, key = { it.time }) { QuoteCard(it.quote, it.time, home, quotes, onToggle) }
        today.nextTime?.let { item { Text("A próxima chega às $it.") } }
    }
}

/** Escolhe o formato e o fundo do cartão, ou compartilha só o texto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareDialog(quote: Quote, home: Home, quotes: QuotesRepository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var format by remember { mutableStateOf(CardFormat.STORIES) }
    var background by remember { mutableStateOf(CardBackground.DAWN) }
    val premium = home.preferences.premium
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compartilhar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Formato", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardFormat.entries.forEach { FilterChip(selected = format == it, onClick = { format = it }, label = { Text(it.label) }) }
                }
                Text("Fundo", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardBackground.entries.forEach {
                        val locked = it.premium && !premium
                        FilterChip(
                            selected = background == it,
                            onClick = { background = it },
                            enabled = !locked,
                            label = { Text(if (locked) "${it.label} (Premium)" else it.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val category = home.preferences.categoryName(quote.category)
                ShareCard.share(context, ShareCard.render(quote.text, category, format, background))
                onDismiss()
            }) { Text("Compartilhar imagem") }
        },
        dismissButton = {
            TextButton(onClick = { context.share(quotes.shareText(quote)); onDismiss() }) { Text("Só texto") }
        },
    )
}

@Composable
private fun StreakCard(streak: Streak) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val days = if (streak.current == 1) "1 dia" else "${streak.current} dias"
            Text("Sequência: $days", style = MaterialTheme.typography.titleLarge)
            if (streak.celebrating) Text("Parabéns! Você chegou a $days seguidos.", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Recorde: ${streak.best} · Perdões neste mês: ${streak.forgivesLeft}",
                style = MaterialTheme.typography.labelMedium,
            )
            if (streak.forgiven) Text("Um perdão do mês salvou a sua sequência.", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun FavoritesScreen(home: Home, quotes: QuotesRepository, onToggle: (Quote) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Favoritos", style = MaterialTheme.typography.headlineLarge) }
        if (home.favorites.isEmpty()) item { Text("Toque no coração para guardar uma frase aqui.") }
        items(home.favorites, key = { it.id }) { QuoteCard(it, null, home, quotes, onToggle) }
    }
}

@Composable
private fun QuoteCard(quote: Quote, time: String?, home: Home, quotes: QuotesRepository, onToggle: (Quote) -> Unit) {
    val context = LocalContext.current
    val favorite = home.favorites.any { it.id == quote.id }
    var sharing by remember { mutableStateOf(false) }
    if (sharing) {
        ShareDialog(quote, home, quotes, onDismiss = { sharing = false })
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            val category = home.preferences.categoryName(quote.category)
            Text(listOfNotNull(time, category).joinToString(" · "), style = MaterialTheme.typography.labelMedium)
            Text(quote.text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                // Frase própria não vai para os favoritos: ela já é sua.
                if (!quote.custom) IconButton(onClick = { onToggle(quote) }) {
                    Icon(
                        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (favorite) "Remover dos favoritos" else "Favoritar",
                    )
                }
                IconButton(onClick = { sharing = true }) {
                    Icon(Icons.Filled.Share, contentDescription = "Compartilhar")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    user: User,
    premium: Boolean,
    privacyUrl: String,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onSetup: () -> Unit,
    onCustom: () -> Unit,
    onPremium: () -> Unit,
    onSignOut: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var confirming by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineLarge)
        Text("${user.name}\n${user.email}\nPlano: ${if (premium) "Premium" else "Grátis"}")
        Button(onClick = onPremium, modifier = Modifier.fillMaxWidth()) {
            Text(if (premium) "Minha assinatura" else "Conhecer o Premium")
        }
        OutlinedButton(onClick = onSetup, modifier = Modifier.fillMaxWidth()) { Text("Mensagens e horários") }
        OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth()) { Text("Minhas frases") }
        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(selected = theme == mode, onClick = { onTheme(mode) }, label = { Text(mode.label) })
            }
        }
        OutlinedButton(onClick = { context.open(privacyUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Política de privacidade") }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sair") }
        TextButton(onClick = { confirming = true }) { Text("Excluir conta", color = MaterialTheme.colorScheme.error) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Excluir conta?") },
            text = { Text("Tudo é apagado e não dá para desfazer. A assinatura precisa ser cancelada no Google Play.") },
            confirmButton = { TextButton(onClick = { confirming = false; onDelete() }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Voltar") } },
        )
    }
}

@Composable
fun ErrorRetry(message: String, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, textAlign = TextAlign.Center)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) { Text("Tentar de novo") }
        TextButton(onClick = onSignOut) { Text("Sair") }
    }
}

fun Context.open(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

private fun Context.share(text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, null))
}
