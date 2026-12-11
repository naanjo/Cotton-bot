package com.example.timer

enum class TimerPhase {
    NONE,
    RUNNING,
    FINISHED
}

data class TimerProposal(
    val durationSeconds: Int,
    val label: String?
)

data class TimerUiState(
    val phase: TimerPhase = TimerPhase.NONE,
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val label: String? = null,
    val endTimeMillis: Long = 0L,
    val isMinimized: Boolean = false,
    val pendingProposal: TimerProposal? = null
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isActiveOrFinished: Boolean
        get() = phase != TimerPhase.NONE
}

fun formatDurationClock(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}

fun formatDurationKorean(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return buildList {
        if (h > 0) add("${h}시간")
        if (m > 0) add("${m}분")
        if (s > 0 || isEmpty()) add("${s}초")
    }.joinToString(" ")
}
