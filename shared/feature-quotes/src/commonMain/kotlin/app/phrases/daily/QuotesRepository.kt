package app.phrases.daily

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.datetime.TimeZone

/** Tudo o que as telas principais precisam, buscado de uma vez. */
data class Home(
    val preferences: Preferences,
    val plan: List<Message>,
    val favorites: List<Quote>,
    val streak: Streak? = null,
)

data class HomeResult(val home: Home? = null, val error: String? = null)

data class CustomResult(val custom: CustomQuotes? = null, val error: String? = null)

class QuotesRepository(private val api: Api) {
    val privacyUrl: String get() = api.privacyUrl

    suspend fun load(): HomeResult {
        var home: Home? = null
        val error = errorOf {
            val preferences = api.preferences()
            val plan = api.schedule(Moment.now().date, daysToPlan(preferences.perDay))
            val favorites = api.favorites()
            // A sequência é um extra: se falhar, o resto da tela continua funcionando.
            val streak = try { api.openStreak(Moment.now().date) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            home = Home(preferences, plan, favorites, streak)
        }
        return HomeResult(home, error)
    }

    suspend fun save(perDay: Int, periods: List<String>, times: List<String>, categories: List<String>, customMode: String): String? {
        if (periods.isEmpty()) return "Escolha pelo menos um período."
        if (times.isNotEmpty() && times.toSet().size != perDay) return "Escolha horários diferentes para cada mensagem."
        return errorOf { api.savePreferences(PreferencesRequest(perDay, periods, times, categories, customMode)) }
    }

    /** Só muda como as frases próprias entram; o resto das preferências fica como está. */
    suspend fun saveCustomMode(preferences: Preferences, mode: String): String? =
        errorOf {
            api.savePreferences(
                PreferencesRequest(preferences.perDay, preferences.periods, preferences.times, preferences.categories, mode),
            )
        }

    suspend fun loadCustom(): CustomResult {
        var custom: CustomQuotes? = null
        val error = errorOf { custom = api.customQuotes() }
        return CustomResult(custom, error)
    }

    /** Texto vazio ou grande demais nem chega ao servidor. */
    private fun customProblem(text: String, maxLength: Int): String? = when {
        text.isBlank() -> "Escreva alguma coisa."
        text.trim().length > maxLength -> "Use no máximo $maxLength caracteres."
        else -> null
    }

    suspend fun addCustom(text: String, category: String, maxLength: Int): String? =
        customProblem(text, maxLength) ?: errorOf { api.addCustomQuote(CustomQuoteRequest(text.trim(), category)) }

    suspend fun updateCustom(id: Int, text: String, category: String, maxLength: Int): String? =
        customProblem(text, maxLength) ?: errorOf { api.updateCustomQuote(id, CustomQuoteRequest(text.trim(), category)) }

    suspend fun deleteCustom(id: Int): String? = errorOf { api.deleteCustomQuote(id) }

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
