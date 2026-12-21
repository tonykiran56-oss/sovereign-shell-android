package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.actions.StructuredOutputParser
import com.example.data.AppSettingsRepository
import com.example.data.MemoryDatabaseHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

object NotificationCaptureBus {
    private val _capturedEvents = MutableStateFlow(0)
    val capturedEvents: StateFlow<Int> = _capturedEvents.asStateFlow()
    private val counter = AtomicInteger(0)

    fun notifyCaptured() {
        _capturedEvents.value = counter.incrementAndGet()
    }
}

object NotificationAccessHelper {
    fun isAccessGranted(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        if (flat.isBlank()) return false
        val expected = ComponentName(context, SovereignNotificationListener::class.java).flattenToString()
        val shortExpected = "${context.packageName}/${SovereignNotificationListener::class.java.name}"
        return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.equals(shortExpected, ignoreCase = true) }
    }

    fun openAccessSettings(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/**
 * Strictly opt-in local NotificationListenerService (v10.3):
 * Captures relevant SMS/bank/delivery/calendar notifications, extracts structured JSON
 * (amount, currency, date, track_number, summary) on-device, and saves them into SQLite `memory.db`
 * (`source = "sms_json"`). Zero cloud upload.
 */
class SovereignNotificationListener : NotificationListenerService() {

    private val worker = Executors.newSingleThreadExecutor()
    private val recentHashes = LinkedHashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.ifBlank { null }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && body.isBlank()) return

        worker.execute {
            runCatching {
                val repo = AppSettingsRepository(applicationContext)
                if (!repo.loadSettings().notificationCaptureEnabled) return@execute

                if (!StructuredOutputParser.isRelevantNotification(title, body)) return@execute

                val nowMs = System.currentTimeMillis()
                val dedupKey = "${sbn.packageName}|$title|$body".hashCode().toString()
                synchronized(recentHashes) {
                    val lastSeen = recentHashes[dedupKey]
                    if (lastSeen != null && nowMs - lastSeen < DEDUP_WINDOW_MS) {
                        return@execute
                    }
                    recentHashes[dedupKey] = nowMs
                    if (recentHashes.size > MAX_DEDUP_ENTRIES) {
                        val oldestKey = recentHashes.keys.firstOrNull()
                        if (oldestKey != null) recentHashes.remove(oldestKey)
                    }
                }

                val appLabel = runCatching {
                    val pm = applicationContext.packageManager
                    val info = pm.getApplicationInfo(sbn.packageName, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(sbn.packageName.substringAfterLast('.'))

                val record = StructuredOutputParser.extractNotificationHeuristic(
                    appLabel = appLabel,
                    title = title,
                    body = body,
                    nowMs = nowMs
                )
                val entry = StructuredOutputParser.toMemoryEntry(record, nowMs)
                MemoryDatabaseHelper(applicationContext).upsertEntry(entry)
                NotificationCaptureBus.notifyCaptured()
            }
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 60_000L
        private const val MAX_DEDUP_ENTRIES = 64
    }
}
