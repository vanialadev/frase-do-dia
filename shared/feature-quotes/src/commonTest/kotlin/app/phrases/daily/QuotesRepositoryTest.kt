package app.phrases.daily

import kotlin.test.Test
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
        assertNotNull(repository.save(1, emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun timesMustBeDifferent() = runTest {
        assertNotNull(repository.save(2, listOf("MORNING"), listOf("08:00", "08:00"), emptyList()))
    }
}
