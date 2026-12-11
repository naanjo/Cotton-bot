package com.example.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TIMER_EXPIRED) {
            val label = intent.getStringExtra(EXTRA_LABEL)
            val serviceIntent = Intent(context, TimerForegroundService::class.java).apply {
                action = TimerForegroundService.ACTION_TIMER_EXPIRED
                putExtra(EXTRA_LABEL, label)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }

    companion object {
        const val ACTION_TIMER_EXPIRED = "com.example.timer.ACTION_TIMER_EXPIRED"
        const val EXTRA_LABEL = "extra_label"
    }
}
