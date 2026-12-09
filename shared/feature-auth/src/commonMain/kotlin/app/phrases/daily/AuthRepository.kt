package app.phrases.daily

data class AuthResult(val user: User? = null, val error: String? = null)

/** Login pelo Firebase Authentication. Cada plataforma implementa isto com o SDK do Firebase. */
interface AuthGateway : TokenProvider {
    /** false enquanto o arquivo de configuração do Firebase não estiver no projeto. */
    val configured: Boolean
    fun currentUser(): User?
    suspend fun signUp(name: String, email: String, password: String): AuthResult
    suspend fun signIn(email: String, password: String): AuthResult
    /** Devolve a mensagem de erro, ou null se o e-mail de recuperação foi enviado. */
    suspend fun sendPasswordReset(email: String): String?
    /** Apaga o login no Firebase. */
    suspend fun deleteLogin(): String?
    fun signOut()
}

/** As funções que devolvem String? retornam a mensagem de erro, ou null em caso de sucesso. */
class AuthRepository(private val gateway: AuthGateway, private val api: Api) {
    val configured: Boolean get() = gateway.configured

    fun currentUser(): User? = gateway.currentUser()

    fun logout() = gateway.signOut()

    suspend fun register(name: String, email: String, password: String): AuthResult =
        Validators.register(name, email, password)?.let { AuthResult(error = it) }
            ?: gateway.signUp(name.trim(), email.trim(), password)

    suspend fun login(email: String, password: String): AuthResult =
        (Validators.email(email) ?: Validators.password(password))?.let { AuthResult(error = it) }
            ?: gateway.signIn(email.trim(), password)

    suspend fun forgotPassword(email: String): String? =
        Validators.email(email) ?: gateway.sendPasswordReset(email.trim())

    /** Apaga primeiro os dados no servidor e depois o login. */
    suspend fun deleteAccount(): String? =
        errorOf { api.deleteAccount() } ?: gateway.deleteLogin()
}
