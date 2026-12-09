package app.phrases.daily

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** O ID token do Firebase Authentication, renovado pelo SDK de cada plataforma. */
interface TokenProvider {
    suspend fun idToken(): String?
}

@Serializable
data class DeviceRequest(val token: String, val timezone: String, val platform: String)

@Serializable
data class TokenRequest(val token: String)

@Serializable
data class AppleRequest(val transaction: String)

@Serializable
data class GoogleRequest(val productId: String, val purchaseToken: String)

@Serializable
private data class ErrorBody(val error: String)

/** Erro com mensagem pronta para mostrar na tela. */
class ApiException(message: String) : Exception(message)

class Api(private val baseUrl: String, private val tokens: TokenProvider, engine: HttpClientEngine?) {
    constructor(baseUrl: String, tokens: TokenProvider) : this(baseUrl, tokens, null)

    private val json = Json { ignoreUnknownKeys = true }
    private val configure: HttpClientConfig<*>.() -> Unit = {
        install(ContentNegotiation) { json(this@Api.json) }
        // O servidor grátis dorme e pode levar cerca de um minuto para acordar.
        install(HttpTimeout) { requestTimeoutMillis = 90_000; socketTimeoutMillis = 90_000 }
    }
    private val client = if (engine == null) HttpClient(configure) else HttpClient(engine, configure)

    val privacyUrl: String get() = baseUrl.trimEnd('/') + "/privacidade"

    /** Chamado quando o servidor não aceita mais o login. */
    var onSessionExpired: (() -> Unit)? = null

    suspend fun account(): Account = send(HttpMethod.Get, "/me").body()
    /** Apaga os dados no servidor. Quem apaga o login no Firebase é o aparelho. */
    suspend fun deleteAccount() { send(HttpMethod.Delete, "/me") }
    suspend fun registerDevice(request: DeviceRequest) { send(HttpMethod.Put, "/devices", request) }
    suspend fun unregisterDevice(token: String) { send(HttpMethod.Delete, "/devices", TokenRequest(token)) }

    suspend fun preferences(): Preferences = send(HttpMethod.Get, "/preferences").body()
    suspend fun savePreferences(request: PreferencesRequest): Preferences = send(HttpMethod.Put, "/preferences", request).body()
    suspend fun schedule(from: String, days: Int): List<Message> = send(HttpMethod.Get, "/schedule?from=$from&days=$days").body()

    suspend fun openStreak(day: String): Streak = send(HttpMethod.Post, "/streak/open", StreakRequest(day)).body()

    suspend fun customQuotes(): CustomQuotes = send(HttpMethod.Get, "/custom-quotes").body()
    suspend fun addCustomQuote(request: CustomQuoteRequest): CustomQuote = send(HttpMethod.Post, "/custom-quotes", request).body()
    suspend fun updateCustomQuote(id: Int, request: CustomQuoteRequest): CustomQuote = send(HttpMethod.Put, "/custom-quotes/$id", request).body()
    suspend fun deleteCustomQuote(id: Int) { send(HttpMethod.Delete, "/custom-quotes/$id") }

    suspend fun favorites(): List<Quote> = send(HttpMethod.Get, "/favorites").body()
    suspend fun addFavorite(id: Int) { send(HttpMethod.Put, "/favorites/$id") }
    suspend fun removeFavorite(id: Int) { send(HttpMethod.Delete, "/favorites/$id") }

    suspend fun activateApple(request: AppleRequest): Account = send(HttpMethod.Post, "/subscription/apple", request).body()
    suspend fun activateGoogle(request: GoogleRequest): Account = send(HttpMethod.Post, "/subscription/google", request).body()

    private suspend fun send(method: HttpMethod, path: String): HttpResponse = send<Unit>(method, path, null)

    private suspend inline fun <reified T> send(method: HttpMethod, path: String, payload: T?): HttpResponse {
        val token = tokens.idToken()
        val response = try {
            client.request(baseUrl.trimEnd('/') + path) {
                this.method = method
                token?.let { bearerAuth(it) }
                if (payload != null && payload != Unit) {
                    contentType(ContentType.Application.Json)
                    setBody(payload)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("Sem conexão com o servidor. Confira a internet e tente de novo.")
        }
        if (response.status.isSuccess()) {
            return response
        }
        if (response.status.value == 401) onSessionExpired?.invoke()
        val message = runCatching { response.body<ErrorBody>().error }.getOrNull()
        throw ApiException(message ?: "O servidor respondeu com erro (${response.status.value}).")
    }
}

/** Roda a chamada e devolve a mensagem de erro, ou null se deu certo. */
suspend fun errorOf(block: suspend () -> Unit): String? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: ApiException) {
    e.message
} catch (e: Exception) {
    "Algo deu errado. Tente de novo."
}
