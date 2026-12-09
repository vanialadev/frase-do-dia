package app.phrases.daily

import kotlinx.serialization.Serializable

data class User(val name: String, val email: String)

@Serializable
data class Account(val name: String, val email: String, val premium: Boolean = false, val expiresAt: String? = null)

@Serializable
data class Quote(val id: Int, val text: String, val category: String)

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
