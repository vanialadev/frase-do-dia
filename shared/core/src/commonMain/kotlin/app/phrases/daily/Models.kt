package app.phrases.daily

import kotlinx.serialization.Serializable

data class User(val name: String, val email: String)

@Serializable
data class Account(val name: String, val email: String, val premium: Boolean = false, val expiresAt: String? = null)

@Serializable
data class Quote(val id: Int, val text: String, val category: String, val custom: Boolean = false)

/** Sequência de dias lendo a frase. */
@Serializable
data class Streak(
    val current: Int,
    val best: Int,
    val lastDay: String? = null,
    val forgivesLeft: Int = 0,
    val openedToday: Boolean = false,
    val milestone: Int? = null,
    val forgiven: Boolean = false,
) {
    /** Marcos comemorados: 7, 30, 100 e 365 dias. */
    val celebrating: Boolean get() = current in listOf(7, 30, 100, 365)
}

@Serializable
data class StreakRequest(val day: String)

/** Frase escrita pelo próprio usuário. */
@Serializable
data class CustomQuote(val id: Int, val text: String, val category: String)

@Serializable
data class CustomQuotes(val items: List<CustomQuote>, val limit: Int, val maxLength: Int, val premium: Boolean)

@Serializable
data class CustomQuoteRequest(val text: String, val category: String)

/** Como as frases próprias entram na rotação. */
object CustomMode {
    const val MIXED = "MIXED"
    const val ONLY_MINE = "ONLY_MINE"
}

@Serializable
data class Message(val date: String, val time: String, val quote: Quote)

@Serializable
data class CategoryOption(val id: String, val name: String, val premium: Boolean, val locked: Boolean)

@Serializable
data class Preferences(
    val configured: Boolean,
    val perDay: Int,
    val periods: List<String>,
    val times: List<String>,
    val categories: List<String>,
    val premium: Boolean,
    val limit: Int,
    val options: List<CategoryOption>,
    val customMode: String = CustomMode.MIXED,
) {
    fun categoryName(id: String): String = options.firstOrNull { it.id == id }?.name ?: id
}

/** O que a pessoa escolhe na tela de configuração. */
@Serializable
data class PreferencesRequest(
    val perDay: Int,
    val periods: List<String>,
    val times: List<String>,
    val categories: List<String>,
    val customMode: String,
)

/** Os planos à venda. Preço e teste grátis vêm da loja; os ids são os mesmos na Apple e no Google. */
data class Plan(val id: String, val name: String)

object Plans {
    val all = listOf(
        Plan("premium_monthly", "Mensal"),
        Plan("premium_semiannual", "Semestral"),
        Plan("premium_yearly", "Anual"),
    )
}
