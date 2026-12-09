package app.phrases.daily

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

private class FakeGateway : AuthGateway {
    var calls = 0
    override val configured = true
    override fun currentUser(): User? = null
    override suspend fun idToken(): String? = null
    override suspend fun signUp(name: String, email: String, password: String): AuthResult {
        calls++
        return AuthResult(User(name, email))
    }
    override suspend fun signIn(email: String, password: String): AuthResult {
        calls++
        return AuthResult(User("Ana", email))
    }
    override suspend fun sendPasswordReset(email: String): String? {
        calls++
        return null
    }
    override suspend fun deleteLogin(): String? = null
    override fun signOut() {}
}

class AuthRepositoryTest {
    private val gateway = FakeGateway()
    private val repository = AuthRepository(gateway, Api("http://invalido.invalid", gateway))

    @Test
    fun invalidDataNeverReachesFirebase() = runTest {
        assertNotNull(repository.register("Ana", "ana", "12345678").error)
        assertNotNull(repository.login("ana@exemplo.com", "123").error)
        assertNotNull(repository.forgotPassword("ana"))
        assertEquals(0, gateway.calls)
    }

    @Test
    fun validDataGoesToFirebase() = runTest {
        assertNull(repository.register("Ana", " ana@exemplo.com ", "12345678").error)
        assertNull(repository.login("ana@exemplo.com", "12345678").error)
        assertNull(repository.forgotPassword("ana@exemplo.com"))
        assertEquals(3, gateway.calls)
    }
}
