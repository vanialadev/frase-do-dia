package app.phrases.daily

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PhrasesMessagingService : FirebaseMessagingService() {
    // Com o app fechado o próprio Firebase mostra o aviso. Com o app aberto, mostramos aqui.
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.notification ?: return
        Push.createChannel(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, Push.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(data.title)
            .setContentText(data.body)
            .setStyle(Notification.BigTextStyle().bigText(data.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(System.currentTimeMillis().toInt(), notification)
    }

    // O novo token vai para o servidor na próxima vez que o app abrir.
    override fun onNewToken(token: String) = Unit
}
