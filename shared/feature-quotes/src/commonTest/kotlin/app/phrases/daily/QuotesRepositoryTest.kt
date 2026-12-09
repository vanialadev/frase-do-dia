package app.phrases.daily

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest

private object NoToken : TokenProvider {
    override suspend fun idToken(): String? = null
}

class QuotesRepositoryTest {
    // Endereço inválido: estas regras precisam falhar antes de chamar o servidor.
    private val repository = QuotesRepository(Api("http://invalido.invalid", NoToken))

    @Test
    fun needsAPeriod() = runTest {
        assertNotNull(repository.save(1, emptyList(), emptyList(), emptyList(), CustomMode.MIXED))
    }

    @Test
    fun timesMustBeDifferent() = runTest {
        assertNotNull(repository.save(2, listOf("MORNING"), listOf("08:00", "08:00"), emptyList(), CustomMode.MIXED))
    }
}

class CustomQuotesTest {
    private val repository = QuotesRepository(Api("http://invalido.invalid", NoToken))

    @Test
    fun invalidCustomQuoteNeverReachesTheServer() = runTest {
        assertEquals("Escreva alguma coisa.", repository.addCustom("   ", "MOTIVACAO", 280))
        assertEquals("Use no máximo 10 caracteres.", repository.addCustom("x".repeat(11), "MOTIVACAO", 10))
        assertEquals("Escreva alguma coisa.", repository.updateCustom(1, "", "MOTIVACAO", 280))
    }
}
