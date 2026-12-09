package app.phrases.daily

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.userProfileChangeRequest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await

/** Login, cadastro e recuperação de senha pelo Firebase Authentication. */
class FirebaseAuthGateway(context: Context) : AuthGateway {
    override val configured = FirebaseApp.getApps(context).isNotEmpty()
    private val auth: FirebaseAuth? get() = if (configured) FirebaseAuth.getInstance() else null

    override fun currentUser(): User? = auth?.currentUser?.let {
        User(it.displayName?.takeIf(String::isNotBlank) ?: it.email.orEmpty().substringBefore('@'), it.email.orEmpty())
    }

    override suspend fun idToken(): String? = try {
        auth?.currentUser?.getIdToken(false)?.await()?.token
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthResult = attempt {
        val user = auth!!.createUserWithEmailAndPassword(email, password).await().user!!
        user.updateProfile(userProfileChangeRequest { displayName = name }).await()
        // Renova o token para o servidor já receber o nome.
        user.getIdToken(true).await()
        AuthResult(user = User(name, email))
    }

    override suspend fun signIn(email: String, password: String): AuthResult = attempt {
        val user = auth!!.signInWithEmailAndPassword(email, password).await().user!!
        AuthResult(user = currentUser() ?: User(user.email.orEmpty(), email))
    }

    override suspend fun sendPasswordReset(email: String): String? = try {
        auth!!.sendPasswordResetEmail(email).await()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        // Não revela se o e-mail tem conta.
        null
    } catch (e: Exception) {
        message(e)
    }

    override suspend fun deleteLogin(): String? = try {
        auth?.currentUser?.delete()?.await()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        message(e)
    }

    override fun signOut() {
        auth?.signOut()
    }

    private suspend fun attempt(block: suspend () -> AuthResult): AuthResult {
        if (!configured) return AuthResult(error = "O Firebase ainda não foi configurado neste app.")
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthResult(error = message(e))
        }
    }

    private fun message(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException -> "Escolha uma senha mais forte."
        is FirebaseAuthUserCollisionException -> "Já existe uma conta com esse e-mail."
        is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException -> "E-mail ou senha incorretos."
        is FirebaseAuthRecentLoginRequiredException -> "Por segurança, saia, entre de novo e tente excluir a conta."
        is FirebaseTooManyRequestsException -> "Muitas tentativas. Espere um pouco."
        is FirebaseNetworkException -> "Sem conexão. Confira a internet e tente de novo."
        else -> "Algo deu errado. Tente de novo."
    }
}
