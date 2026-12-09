package app.phrases.daily

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await

/** Avisos pelo Firebase Cloud Messaging: o servidor envia no horário escolhido. */
object Push {
    const val CHANNEL = "frases"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Frases do dia", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun preferences(context: Context) = context.getSharedPreferences("push", Context.MODE_PRIVATE)

    private suspend fun token(context: Context): String? = try {
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseMessaging.getInstance().token.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Diz ao servidor qual aparelho recebe os avisos (e o fuso horário dele). */
    suspend fun register(context: Context, quotes: QuotesRepository) {
        val token = token(context) ?: return
        if (quotes.registerDevice(token, "ANDROID") == null) preferences(context).edit().putString("token", token).apply()
    }

    /** Ao sair da conta: este aparelho para de receber os avisos dela. */
    suspend fun unregister(context: Context, quotes: QuotesRepository) {
        val token = preferences(context).getString("token", null) ?: return
        quotes.unregisterDevice(token)
        preferences(context).edit().clear().apply()
    }
}
