package app.phrases.daily

import kotlinx.datetime.TimeZone

/** Tudo o que as telas principais precisam, buscado de uma vez. */
data class Home(
    val preferences: Preferences,
    val plan: List<Message>,
    val favorites: List<Quote>,
)

data class HomeResult(val home: Home? = null, val error: String? = null)

class QuotesRepository(private val api: Api) {
    val privacyUrl: String get() = api.privacyUrl

    suspend fun load(): HomeResult {
        var home: Home? = null
        val error = errorOf {
            val preferences = api.preferences()
            val plan = api.schedule(Moment.now().date, daysToPlan(preferences.perDay))
            home = Home(preferences, plan, api.favorites())
        }
        return HomeResult(home, error)
    }

    suspend fun save(perDay: Int, periods: List<String>, times: List<String>, categories: List<String>): String? {
        if (periods.isEmpty()) return "Escolha pelo menos um período."
        if (times.isNotEmpty() && times.toSet().size != perDay) return "Escolha horários diferentes para cada mensagem."
        return errorOf { api.savePreferences(PreferencesRequest(perDay, periods, times, categories)) }
    }

    suspend fun setFavorite(quote: Quote, favorite: Boolean): String? =
        errorOf { if (favorite) api.addFavorite(quote.id) else api.removeFavorite(quote.id) }

    suspend fun activateApple(transaction: String): String? = errorOf { api.activateApple(AppleRequest(transaction)) }

    suspend fun activateGoogle(productId: String, purchaseToken: String): String? =
        errorOf { api.activateGoogle(GoogleRequest(productId, purchaseToken)) }

    /** Guarda no servidor o aparelho que recebe os avisos, com o fuso horário dele. */
    suspend fun registerDevice(token: String, platform: String): String? =
        errorOf { api.registerDevice(DeviceRequest(token, TimeZone.currentSystemDefault().id, platform)) }

    suspend fun unregisterDevice(token: String): String? = errorOf { api.unregisterDevice(token) }

    fun shareText(quote: Quote): String = "“${quote.text}”\n\nFrase do Dia"
}
