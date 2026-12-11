package com.example.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.audio.SoundEffectsEngine
import com.example.data.settings.AssistantSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val soundEngine: SoundEffectsEngine,
    private val settingsProvider: () -> AssistantSettings
) {
    private val _state = MutableStateFlow(TimerUiState())
    val state: StateFlow<TimerUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var proposalTimeoutJob: Job? = null

    init {
        TimerSignalBus.onExpiredCallback = {
            scope.launch { handleTimerFinished() }
        }
    }

    fun requestTimer(durationSeconds: Int, label: String?): Boolean {
        val safeDuration = durationSeconds.coerceIn(1, 86400)
        val current = _state.value
        return if (current.phase == TimerPhase.RUNNING) {
            // Ask confirmation on left pane while existing timer continues running
            _state.update {
                it.copy(
                    isMinimized = false,
                    pendingProposal = TimerProposal(safeDuration, label)
                )
            }
            startProposalTimeout()
            false
        } else {
            startTimerInternal(safeDuration, label)
            true
        }
    }

    fun confirmPendingProposal() {
        val proposal = _state.value.pendingProposal ?: return
        proposalTimeoutJob?.cancel()
        startTimerInternal(proposal.durationSeconds, proposal.label)
    }

    fun cancelPendingProposal() {
        proposalTimeoutJob?.cancel()
        _state.update { it.copy(pendingProposal = null) }
    }

    fun restartLastTimer() {
        val total = _state.value.totalSeconds.takeIf { it > 0 } ?: return
        val label = _state.value.label
        soundEngine.stopAlarmLoop()
        startTimerInternal(total, label)
    }

    fun stopAndClearTimer() {
        tickerJob?.cancel()
        proposalTimeoutJob?.cancel()
        soundEngine.stopAlarmLoop()
        cancelExactAlarm()
        stopService()
        _state.value = TimerUiState()
    }

    fun setMinimized(minimized: Boolean) {
        if (_state.value.phase == TimerPhase.RUNNING) {
            _state.update { it.copy(isMinimized = minimized) }
        }
    }

    private fun startProposalTimeout() {
        proposalTimeoutJob?.cancel()
        proposalTimeoutJob = scope.launch {
            delay(10_000L)
            _state.update { it.copy(pendingProposal = null) }
        }
    }

    private fun startTimerInternal(durationSeconds: Int, label: String?) {
        tickerJob?.cancel()
        soundEngine.stopAlarmLoop()

        val now = System.currentTimeMillis()
        val endMillis = now + durationSeconds * 1000L

        _state.value = TimerUiState(
            phase = TimerPhase.RUNNING,
            totalSeconds = durationSeconds,
            remainingSeconds = durationSeconds,
            label = label,
            endTimeMillis = endMillis,
            isMinimized = false,
            pendingProposal = null
        )

        scheduleExactAlarm(endMillis + 420L, label)
        startForegroundService(durationSeconds, label)

        tickerJob = scope.launch {
            var lastSecond = durationSeconds
            while (isActive) {
                val remMs = endMillis - System.currentTimeMillis()
                val remSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)

                if (remSec != lastSecond) {
                    lastSecond = remSec
                    _state.update { it.copy(remainingSeconds = remSec) }
                    updateForegroundService(remSec, label)

                    val s = settingsProvider()
                    if (remSec > 0 && s.timerTickEnabled) {
                        soundEngine.playTimerTick(volume = s.timerTickVolume)
                    }
                }

                if (remMs <= 0L) {
                    _state.update { it.copy(remainingSeconds = 0) }
                    delay(400L)
                    handleTimerFinished()
                    break
                }
                delay(200L)
            }
        }
    }

    private fun handleTimerFinished() {
        if (_state.value.phase == TimerPhase.FINISHED) return
        tickerJob?.cancel()
        proposalTimeoutJob?.cancel()
        cancelExactAlarm()

        _state.update {
            it.copy(
                phase = TimerPhase.FINISHED,
                remainingSeconds = 0,
                isMinimized = false,
                pendingProposal = null
            )
        }

        val s = settingsProvider()
        soundEngine.startAlarmLoop(
            volume = s.soundVolume.coerceAtLeast(0.5f)
        )
    }

    private fun scheduleExactAlarm(triggerAtMillis: Long, label: String?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_TIMER_EXPIRED
            putExtra(TimerAlarmReceiver.EXTRA_LABEL, label)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: SecurityException) {
            Log.w("TimerController", "Exact alarm fallback used: ${e.message}")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelExactAlarm() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_TIMER_EXPIRED
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
        }
    }

    private fun startForegroundService(remainingSec: Int, label: String?) {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_START
            putExtra(TimerForegroundService.EXTRA_REMAINING_SEC, remainingSec)
            putExtra(TimerForegroundService.EXTRA_LABEL, label)
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            Log.w("TimerController", "Could not start FGS: ${e.message}")
        }
    }

    private fun updateForegroundService(remainingSec: Int, label: String?) {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_UPDATE
            putExtra(TimerForegroundService.EXTRA_REMAINING_SEC, remainingSec)
            putExtra(TimerForegroundService.EXTRA_LABEL, label)
        }
        try {
            context.startService(intent)
        } catch (_: Exception) {
        }
    }

    private fun stopService() {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_STOP
        }
        try {
            context.startService(intent)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val ALARM_REQUEST_CODE = 4102
    }
}
