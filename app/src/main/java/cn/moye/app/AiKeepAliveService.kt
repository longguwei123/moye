package cn.moye.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Reference-counted ForegroundService + Partial WakeLock + WifiLock manager
 * so long-running AI reasoning tasks (e.g. deepseek-v4-pro 45-90s deep generation)
 * continue running uninterrupted when the user switches apps or locks the screen,
 * and release all system resources the instant generation finishes.
 */
object AiKeepAliveManager {
    private const val MAX_LEASE_MS = 10 * 60 * 1000L

    private data class Lease(val label: String, val startedAtMs: Long)

    private val activeLeases = ConcurrentHashMap<String, Lease>()

    @Volatile
    private var latestProgressNote: String = ""

    fun acquire(context: Context?, label: String): String {
        val token = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        pruneExpired(now)
        activeLeases[token] = Lease(label.ifBlank { "AI 创作推演" }, now)
        latestProgressNote = ""
        if (context != null) {
            syncService(context.applicationContext)
        }
        return token
    }

    fun updateProgress(context: Context?, progressNote: String) {
        if (context == null || activeLeases.isEmpty()) return
        latestProgressNote = progressNote
        syncService(context.applicationContext, progressOnly = true)
    }

    fun release(context: Context?, token: String?) {
        if (token.isNullOrEmpty()) return
        activeLeases.remove(token)
        pruneExpired(System.currentTimeMillis())
        if (activeLeases.isEmpty()) {
            latestProgressNote = ""
        }
        if (context != null) {
            syncService(context.applicationContext)
        }
    }

    fun forceClearAll() {
        activeLeases.clear()
        latestProgressNote = ""
    }

    fun currentSummary(): String? {
        pruneExpired(System.currentTimeMillis())
        val first = activeLeases.values.minByOrNull { it.startedAtMs } ?: return null
        val count = activeLeases.size
        val base = if (count > 1) "${first.label}（共 $count 项）" else first.label
        return if (latestProgressNote.isNotBlank()) "$base · $latestProgressNote" else base
    }

    fun hasActiveWork(): Boolean {
        pruneExpired(System.currentTimeMillis())
        return activeLeases.isNotEmpty()
    }

    private fun pruneExpired(now: Long) {
        val iter = activeLeases.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.value.startedAtMs > MAX_LEASE_MS) {
                iter.remove()
            }
        }
    }

    private fun syncService(appContext: Context, progressOnly: Boolean = false) {
        try {
            val summary = currentSummary()
            if (summary != null) {
                val intent = Intent(appContext, AiKeepAliveService::class.java).apply {
                    action = if (progressOnly) AiKeepAliveService.ACTION_UPDATE else AiKeepAliveService.ACTION_START
                    putExtra(AiKeepAliveService.EXTRA_SUMMARY, summary)
                }
                if (progressOnly) {
                    // Only update if already started; startService is lightweight for ongoing FGS.
                    appContext.startService(intent)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appContext.startForegroundService(intent)
                } else {
                    appContext.startService(intent)
                }
            } else {
                appContext.stopService(Intent(appContext, AiKeepAliveService::class.java))
            }
        } catch (_: Throwable) {
            // Safe fallback on unit-test stubs or strict background start edge cases.
        }
    }
}

class AiKeepAliveService : Service() {

    companion object {
        const val CHANNEL_ID = "moye_ai_keep_alive"
        const val NOTIFICATION_ID = 10488
        const val ACTION_START = "cn.moye.app.AI_KEEP_ALIVE_START"
        const val ACTION_UPDATE = "cn.moye.app.AI_KEEP_ALIVE_UPDATE"
        const val EXTRA_SUMMARY = "summary"
        private const val WAKELOCK_TIMEOUT_MS = 10 * 60 * 1000L
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val summary = intent?.getStringExtra(EXTRA_SUMMARY)
            ?: AiKeepAliveManager.currentSummary()

        if (summary == null || !AiKeepAliveManager.hasActiveWork()) {
            releaseLocks()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(summary)
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            acquireLocksIfNeeded()
        } catch (_: Throwable) {
            releaseLocks()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        AiKeepAliveManager.forceClearAll()
        releaseLocks()
        stopForegroundCompat()
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        AiKeepAliveManager.forceClearAll()
        releaseLocks()
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireLocksIfNeeded() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && wakeLock?.isHeld != true) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "moye:ai_keep_alive").apply {
                    setReferenceCounted(false)
                    acquire(WAKELOCK_TIMEOUT_MS)
                }
            }
        } catch (_: Throwable) {
        }
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null && wifiLock?.isHeld != true) {
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "moye:ai_wifi_lock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {
        } finally {
            wakeLock = null
        }
        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        } catch (_: Throwable) {
        } finally {
            wifiLock = null
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "AI 后台推演保活",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "保障锁屏或切换应用时 AI 推演与创作不中断，完成后自动消失"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(summary: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(this, 0, launchIntent, piFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("墨页 AI 正在后台推演中")
            .setContentText(summary)
            .setSubText("锁屏或切应用不会中断，完成后自动关闭")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent)
            .build()
    }
}
