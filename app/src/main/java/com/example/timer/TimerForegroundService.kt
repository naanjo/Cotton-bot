package com.example.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class TimerForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "타이머" }
                val remaining = intent.getIntExtra(EXTRA_REMAINING_SEC, 0)
                val notification = buildNotification(
                    title = "$label 실행 중",
                    text = "${formatDurationClock(remaining)} 남음",
                    isAlarm = false
                )
                startForegroundCompat(notification)
            }
            ACTION_UPDATE -> {
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "타이머" }
                val remaining = intent.getIntExtra(EXTRA_REMAINING_SEC, 0)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(
                    NOTIFICATION_ID,
                    buildNotification("$label 실행 중", "${formatDurationClock(remaining)} 남음", isAlarm = false)
                )
            }
            ACTION_TIMER_EXPIRED -> {
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "타이머" }
                val notification = buildNotification(
                    title = "$label 종료!",
                    text = "설정한 시간이 끝났습니다.",
                    isAlarm = true
                )
                startForegroundCompat(notification)
                TimerSignalBus.notifyExpired()
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.timer_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = getString(R.string.timer_channel_desc)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String, text: String, isAlarm: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(!isAlarm)
            .setOnlyAlertOnce(!isAlarm)
            .setPriority(if (isAlarm) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setCategory(if (isAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "eye_assistant_timer_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START = "com.example.timer.START"
        const val ACTION_UPDATE = "com.example.timer.UPDATE"
        const val ACTION_TIMER_EXPIRED = "com.example.timer.EXPIRED"
        const val ACTION_STOP = "com.example.timer.STOP"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_REMAINING_SEC = "extra_remaining_sec"
    }
}

object TimerSignalBus {
    @Volatile
    var onExpiredCallback: (() -> Unit)? = null

    fun notifyExpired() {
        onExpiredCallback?.invoke()
    }
}
