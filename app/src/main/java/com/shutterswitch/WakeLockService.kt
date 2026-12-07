package com.shutterswitch

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WakeLockService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var endTimeMillis: Long? = null
    private var isScreenReceiverRegistered = false

    companion object {
        const val CHANNEL_ID = "shutter_switch_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.shutterswitch.ACTION_STOP"
        const val ACTION_UPDATE_SETTINGS = "com.shutterswitch.ACTION_UPDATE_SETTINGS"

        val isServiceRunning = MutableStateFlow(false)
        val remainingSeconds = MutableStateFlow<Long?>(null)
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val mode = NoSleepPrefs.getKeepAwakeMode(this@WakeLockService)
                    if (mode == KeepAwakeMode.ONE_TIME) {
                        stopSelf()
                    } else {
                        // Release while screen is locked/off, then re-arm on ACTION_SCREEN_ON
                        releaseWakeLock()
                        cancelTimer()
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    val mode = NoSleepPrefs.getKeepAwakeMode(this@WakeLockService)
                    if (mode == KeepAwakeMode.ALWAYS && isServiceRunning.value) {
                        armSession()
                    }
                }
            }
        }
    }

    private val timerTickRunnable = object : Runnable {
        override fun run() {
            val end = endTimeMillis ?: run {
                remainingSeconds.value = null
                return
            }
            val remainingMs = end - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                remainingSeconds.value = 0L
                stopSelf()
                return
            }
            remainingSeconds.value = (remainingMs + 999L) / 1000L
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerScreenStateReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)

        isServiceRunning.value = true
        TileService.requestListeningState(
            this,
            ComponentName(this, ShutterTileService::class.java)
        )

        armSession()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelTimer()
        releaseWakeLock()
        unregisterScreenStateReceiver()
        isServiceRunning.value = false
        remainingSeconds.value = null
        TileService.requestListeningState(
            this,
            ComponentName(this, ShutterTileService::class.java)
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun armSession() {
        val timeoutMinutes = NoSleepPrefs.getTimeoutMinutes(this)
        acquireScreenWakeLock(timeoutMinutes)
        startTimer(timeoutMinutes)
        updateNotification()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("WakelockTimeout")
    private fun acquireScreenWakeLock(timeoutMinutes: Int) {
        releaseWakeLock()
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val lock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
            "NoSleep::ScreenWakeLock"
        ).apply {
            setReferenceCounted(false)
        }
        if (timeoutMinutes > 0) {
            lock.acquire(timeoutMinutes * 60_000L)
        } else {
            lock.acquire()
        }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            try {
                if (lock.isHeld) {
                    lock.release()
                }
            } catch (_: Exception) {
            } finally {
                wakeLock = null
            }
        }
    }

    private fun startTimer(timeoutMinutes: Int) {
        handler.removeCallbacks(timerTickRunnable)
        if (timeoutMinutes <= 0) {
            endTimeMillis = null
            remainingSeconds.value = null
            return
        }
        val durationMs = timeoutMinutes * 60_000L
        endTimeMillis = System.currentTimeMillis() + durationMs
        remainingSeconds.value = timeoutMinutes * 60L
        handler.postDelayed(timerTickRunnable, 1000L)
    }

    private fun cancelTimer() {
        handler.removeCallbacks(timerTickRunnable)
        endTimeMillis = null
        remainingSeconds.value = null
    }

    private fun registerScreenStateReceiver() {
        if (isScreenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenReceiverRegistered = true
    }

    private fun unregisterScreenStateReceiver() {
        if (!isScreenReceiverRegistered) return
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {
        } finally {
            isScreenReceiverRegistered = false
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "No Sleep",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps screen awake while active"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeLockService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val timeoutMinutes = NoSleepPrefs.getTimeoutMinutes(this)
        val mode = NoSleepPrefs.getKeepAwakeMode(this)
        val modeLabel = if (mode == KeepAwakeMode.ONE_TIME) "One-time" else "All-time"
        val timeText = if (timeoutMinutes > 0) {
            val end = endTimeMillis ?: (System.currentTimeMillis() + timeoutMinutes * 60_000L)
            val formatted = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(end))
            "Until $formatted ($modeLabel)"
        } else {
            "Screen will stay awake ($modeLabel)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("No Sleep — Active")
            .setContentText(timeText)
            .setSmallIcon(R.drawable.logo)
            .setContentIntent(openAppIntent)
            .addAction(0, "Turn Off", stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}
