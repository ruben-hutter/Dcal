package com.dcal.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules and cancels exact alarms for event reminders via [AlarmManager].
 *
 * Uses [AlarmManager.setExactAndAllowWhileIdle] so reminders fire even in
 * Doze mode. Alarms are keyed by eventId (as the PendingIntent request code).
 */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedule a reminder alarm for [eventId] at [triggerAtMillis].
     * The [title] is passed to the receiver for the notification.
     */
    fun schedule(eventId: Long, triggerAtMillis: Long, title: String) {
        if (triggerAtMillis <= System.currentTimeMillis()) return

        val intent = createIntent(eventId, title)
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            intent,
        )
    }

    /** Cancel any pending alarm for [eventId]. */
    fun cancel(eventId: Long) {
        alarmManager.cancel(createIntent(eventId, ""))
    }

    private fun createIntent(eventId: Long, title: String): PendingIntent {
        val intent = Intent(context, EventReminderReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_TITLE, title)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, eventId.toInt(), intent, flags)
    }

    companion object {
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_TITLE = "title"
    }
}
