package com.example.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DeviceCalendarInfo(
    val id: Long,
    val displayName: String,
    val accountName: String
)

data class CalendarEventSummary(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String?
)

data class PendingCalendarEvent(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String?,
    val notes: String?
) {
    fun formattedSummary(): String {
        val dateFmt = SimpleDateFormat("M월 d일 (E)", Locale.KOREAN)
        val timeFmt = SimpleDateFormat("a h:mm", Locale.KOREAN)
        val dateStr = dateFmt.format(Date(startMillis))
        val startStr = timeFmt.format(Date(startMillis))
        val endStr = timeFmt.format(Date(endMillis))
        return buildString {
            append("$title · $dateStr $startStr ~ $endStr")
            if (!location.isNullOrBlank()) append(" ($location)")
        }
    }
}

class CalendarRepository(private val context: Context) {

    fun hasCalendarPermissions(): Boolean {
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return read && write
    }

    suspend fun getWritableCalendars(): List<DeviceCalendarInfo> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermissions()) return@withContext emptyList()
        val list = mutableListOf<DeviceCalendarInfo>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1) ?: "캘린더"
                    val account = cursor.getString(2) ?: ""
                    list.add(DeviceCalendarInfo(id, name, account))
                }
            }
        } catch (_: Exception) {
        }
        list
    }

    suspend fun queryEvents(startDateIso: String, endDateIso: String): Result<List<CalendarEventSummary>> =
        withContext(Dispatchers.IO) {
            if (!hasCalendarPermissions()) {
                return@withContext Result.failure(SecurityException("캘린더 권한이 필요합니다."))
            }
            val startMs = parseDateStartMillis(startDateIso)
            val endMs = parseDateEndMillis(endDateIso)
            val events = mutableListOf<CalendarEventSummary>()
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, startMs)
            ContentUris.appendId(uriBuilder, endMs)

            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION
            )
            try {
                context.contentResolver.query(
                    uriBuilder.build(),
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC"
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        events.add(
                            CalendarEventSummary(
                                title = cursor.getString(0) ?: "(제목 없음)",
                                startMillis = cursor.getLong(1),
                                endMillis = cursor.getLong(2),
                                location = cursor.getString(3)
                            )
                        )
                    }
                }
                Result.success(events)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun insertEvent(
        pending: PendingCalendarEvent,
        preferredCalendarId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermissions()) {
            return@withContext Result.failure(SecurityException("캘린더 권한이 필요합니다."))
        }
        try {
            val calendars = getWritableCalendars()
            val targetId = calendars.firstOrNull { it.id == preferredCalendarId }?.id
                ?: calendars.firstOrNull()?.id
                ?: return@withContext Result.failure(IllegalStateException("저장 가능한 기기 캘린더를 찾지 못했습니다."))

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, targetId)
                put(CalendarContract.Events.TITLE, pending.title)
                put(CalendarContract.Events.DTSTART, pending.startMillis)
                put(CalendarContract.Events.DTEND, pending.endMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                if (!pending.location.isNullOrBlank()) {
                    put(CalendarContract.Events.EVENT_LOCATION, pending.location)
                }
                if (!pending.notes.isNullOrBlank()) {
                    put(CalendarContract.Events.DESCRIPTION, pending.notes)
                }
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            if (uri != null) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("일정을 저장하지 못했습니다."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseProposal(
        title: String,
        startIso: String,
        endIso: String?,
        location: String?,
        notes: String?
    ): PendingCalendarEvent {
        val startMs = parseDateTimeMillis(startIso) ?: (System.currentTimeMillis() + 3600_000L)
        val endMs = endIso?.let { parseDateTimeMillis(it) } ?: (startMs + 3600_000L)
        return PendingCalendarEvent(
            title = title.ifBlank { "새 일정" },
            startMillis = startMs,
            endMillis = if (endMs > startMs) endMs else startMs + 3600_000L,
            location = location,
            notes = notes
        )
    }

    private fun parseDateTimeMillis(iso: String): Long? {
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd"
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                val parsed = sdf.parse(iso.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseDateStartMillis(dateIso: String): Long {
        val parsed = parseDateTimeMillis(dateIso) ?: System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun parseDateEndMillis(dateIso: String): Long {
        val parsed = parseDateTimeMillis(dateIso) ?: System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = parsed
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }
}
