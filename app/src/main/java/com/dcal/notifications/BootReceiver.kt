package com.dcal.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dcal.DcalApp
import com.dcal.data.repository.EventRepository
import com.dcal.data.repository.CalendarRepository
import com.dcal.domain.model.Alarm
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Reschedules all event reminder alarms after device boot.
 *
 * AlarmManager alarms are lost on reboot, so we must re-register every
 * future event alarm when the device starts.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var eventRepository: EventRepository
    @Inject lateinit var calendarRepository: CalendarRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Timber.i("Boot completed — rescheduling alarms")

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                rescheduleAllAlarms()
            } catch (e: Exception) {
                Timber.e(e, "Failed to reschedule alarms on boot")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun rescheduleAllAlarms() {
        val now = System.currentTimeMillis()
        val futureWindow = now + 365L * 24 * 60 * 60 * 1000 // 1 year ahead
        val events = eventRepository.getInRange(now, futureWindow)

        var scheduled = 0
        for (event in events) {
            for (alarm in event.alarms) {
                val triggerAt = event.dtStart - alarm.minutesBefore * 60_000L
                if (triggerAt > now) {
                    alarmScheduler.schedule(event.id, triggerAt, event.summary)
                    scheduled++
                }
            }
        }
        Timber.i("Rescheduled $scheduled alarms for ${events.size} events")
    }
}
