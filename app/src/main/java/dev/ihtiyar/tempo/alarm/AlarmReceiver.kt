package dev.ihtiyar.tempo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.tempo
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Receives fired alarms and notification actions. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_PLAN_ALL) {
            val pending = goAsync()
            context.tempo.appScope.launch {
                try {
                    val app = context.tempo
                    app.planPendingToNext()
                    Notifications.cancelSummary(context)
                    app.scheduler.rescheduleAll()
                } finally {
                    pending.finish()
                }
            }
            return
        }
        val event = AlarmEvent.from(intent) ?: return
        val app = context.tempo
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> {
                        if (event.type == AlarmType.SUMMARY) {
                            Notifications.summary(context)
                        } else if (event.type == AlarmType.RETURN) {
                            Notifications.breakReturn(context, event)
                        } else if (event.rings) {
                            ContextCompat.startForegroundService(
                                context, event.writeTo(Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_RING)),
                            )
                        } else {
                            Notifications.reminder(context, event)
                        }
                        // The ringing alarm replaces the block's "starts soon" notification.
                        if (event.rings) Notifications.cancelReminder(context, event.slotIndex)
                        if (event.type == AlarmType.SNOOZE) app.scheduler.clearSnooze(event.blockKey)
                        app.scheduler.rescheduleAll()
                    }
                    ACTION_BEGIN -> {
                        Notifications.cancelReminder(context, event.slotIndex)
                        AlarmActions.begin(context, event, previousDone = false)
                    }
                    ACTION_SNOOZE -> AlarmActions.snooze(context, event, previousDone = false)
                    ACTION_SKIP -> {
                        Notifications.cancelReminder(context, event.slotIndex)
                        AlarmActions.skip(context, event, previousDone = false)
                    }
                    ACTION_DONE -> AlarmActions.finish(context, event)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "dev.ihtiyar.tempo.FIRE"
        const val ACTION_BEGIN = "dev.ihtiyar.tempo.BEGIN"
        const val ACTION_SNOOZE = "dev.ihtiyar.tempo.SNOOZE"
        const val ACTION_SKIP = "dev.ihtiyar.tempo.SKIP"
        const val ACTION_DONE = "dev.ihtiyar.tempo.DONE"
        const val ACTION_PLAN_ALL = "dev.ihtiyar.tempo.PLAN_ALL"
    }
}

/** Shared business actions used by the alarm screen, notification actions and the app UI. */
object AlarmActions {

    suspend fun mark(context: Context, date: LocalDate, slot: Int, subject: String, status: BlockStatus?) {
        if (slot < 0) return
        val app = context.tempo
        val dao = app.db.dao()
        val key = dev.ihtiyar.tempo.data.plan.blockKey(date, slot)
        val block = app.schedule().blocksOn(date).firstOrNull { it.slotIndex == slot }
        val minutes = block?.let { ChronoUnit.MINUTES.between(it.start, it.end).toInt() } ?: 0
        val old = dao.blockLog(key)
        if (status == null && (old?.snoozeCount ?: 0) == 0) {
            dao.deleteBlockLog(key)
        } else {
            dao.upsertBlockLog(
                (old ?: BlockLog(key, date.toString(), slot, subject, null, minutes))
                    .copy(status = status, minutes = minutes, updatedAt = System.currentTimeMillis()),
            )
        }
    }

    private suspend fun markPrevious(context: Context, e: AlarmEvent) {
        val prev = context.tempo.schedule().blocksOn(e.date).lastOrNull { it.start < e.start && it.slotIndex != e.slotIndex } ?: return
        mark(context, prev.date, prev.slotIndex, prev.subject, BlockStatus.DONE)
    }

    suspend fun begin(context: Context, e: AlarmEvent, previousDone: Boolean) {
        AlarmService.stop(context)
        if (previousDone) markPrevious(context, e)
        mark(context, e.date, e.slotIndex, e.subject, BlockStatus.STARTED)
        context.tempo.scheduler.clearSnooze(e.blockKey)
        context.tempo.scheduler.rescheduleAll()
    }

    /** "Done" from the block-end notification or the block-end alarm. */
    suspend fun finish(context: Context, e: AlarmEvent) {
        AlarmService.stop(context)
        mark(context, e.date, e.slotIndex, e.subject, BlockStatus.DONE)
        Notifications.cancelReminder(context, e.slotIndex)
        context.tempo.scheduler.rescheduleAll()
    }

    suspend fun snooze(context: Context, e: AlarmEvent, previousDone: Boolean) {
        AlarmService.stop(context)
        if (previousDone) markPrevious(context, e)
        if (e.slotIndex >= 0) {
            val dao = context.tempo.db.dao()
            val old = dao.blockLog(e.blockKey)
            dao.upsertBlockLog(
                (old ?: BlockLog(e.blockKey, e.date.toString(), e.slotIndex, e.subject, null, 0))
                    .copy(snoozeCount = (old?.snoozeCount ?: 0) + 1, updatedAt = System.currentTimeMillis()),
            )
        }
        context.tempo.scheduler.snooze(e, context.tempo.settings.current().snoozeMinutes.toLong())
    }

    suspend fun skip(context: Context, e: AlarmEvent, previousDone: Boolean) {
        AlarmService.stop(context)
        if (previousDone) markPrevious(context, e)
        mark(context, e.date, e.slotIndex, e.subject, BlockStatus.SKIPPED)
        context.tempo.scheduler.clearSnooze(e.blockKey)
        context.tempo.scheduler.rescheduleAll()
    }
}

/** Re-registers alarms after reboot, app update, clock or time-zone changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.tempo.appScope.launch {
            try {
                context.tempo.scheduler.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}
