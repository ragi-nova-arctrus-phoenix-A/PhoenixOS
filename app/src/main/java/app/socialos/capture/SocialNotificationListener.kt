package app.socialos.capture

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.socialos.data.SocialMessage
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Opt-in notification capture; does not scrape screens or private app databases. */
class SocialNotificationListener : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val allowedPackages = mapOf(
        "com.instagram.android" to "Instagram",
        "com.whatsapp" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
        "com.discord" to "Discord",
        "com.google.android.apps.messaging" to "Messages",
        "com.android.messaging" to "Messages",
        "com.samsung.android.messaging" to "Messages"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val platform = allowedPackages[sbn.packageName] ?: return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.take(160) ?: return
        val text = extras.getCharSequence("android.text")?.toString()?.take(4000) ?: return
        if (text.isBlank()) return
        if ((sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) return
        serviceScope.launch {
            LocalDatabase.get(this@SocialNotificationListener).messageDao().insert(
                SocialMessage(platform = platform, sender = title, body = text,
                    receivedAt = sbn.postTime,
                    conversationKey = "${sbn.packageName}:${sbn.tag ?: sbn.id}")
            )
        }
    }

    override fun onDestroy() {
        serviceScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }
}
