package app.phrases.daily

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun PremiumScreen(
    premium: Boolean,
    billing: Billing,
    quotes: QuotesRepository,
    onMessage: (String) -> Unit,
    onDone: () -> Unit,
) {
    var offers by remember { mutableStateOf<List<Offer>?>(null) }
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { offers = billing.offers() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Premium", style = MaterialTheme.typography.headlineLarge)
        Text("• Sem anúncios\n• Até 10 mensagens por dia\n• Você escolhe os horários\n• Temas exclusivos")

        if (premium) {
            Text("Sua assinatura está ativa.", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { activity.open("https://play.google.com/store/account/subscriptions") }) {
                Text("Gerenciar no Google Play")
            }
        } else {
            when {
                offers == null -> Text("Buscando os planos…")
                offers!!.isEmpty() -> Text("Os planos ainda não estão disponíveis neste aparelho.")
                else -> offers!!.forEach { offer ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(offer.plan.name, style = MaterialTheme.typography.titleLarge)
                            Text(offer.trial?.let { "$it grátis, depois ${offer.price}" } ?: offer.price)
                            Button(onClick = { billing.buy(activity, offer) }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (offer.trial != null) "Testar grátis" else "Assinar")
                            }
                        }
                    }
                }
            }
            Text(
                "A assinatura renova sozinha até ser cancelada no Google Play. Cancele antes do fim do teste para não ser cobrado.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = {
                scope.launch { if (billing.restore() == 0) onMessage("Nenhuma assinatura encontrada nesta conta Google.") }
            }) { Text("Restaurar compras") }
            // Só existe na versão de desenvolvimento, e o servidor de produção recusa.
            if (BuildConfig.DEBUG) {
                TextButton(onClick = {
                    scope.launch {
                        val failure = quotes.activateGoogle("premium_monthly", "test:${System.currentTimeMillis()}")
                        if (failure == null) onDone() else onMessage(failure)
                    }
                }) { Text("Simular assinatura (teste)") }
            }
        }
        TextButton(onClick = { activity.open(quotes.privacyUrl) }) { Text("Política de privacidade") }
        TextButton(onClick = onDone) { Text("Voltar") }
    }
}
