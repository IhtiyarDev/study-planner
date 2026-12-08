package dev.ihtiyar.tempo.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import dev.ihtiyar.tempo.MainActivity
import dev.ihtiyar.tempo.tempo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Keeps a rolling window of the next alarm events registered with [AlarmManager].
 * Block starts use [AlarmManager.setAlarmClock] (exact, shown as the system's next alarm, Doze-proof);
 * pre-alerts and end-of-block alarms use exact while-idle alarms.
 * Called on app start, after every alarm, after settings/progress changes, on boot and on time changes.
 */
class AlarmScheduler(private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("alarm_state", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    suspend fun rescheduleAll(now: LocalDateTime = LocalDateTime.now()): List<AlarmEvent> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { mutex.withLock {
        val app = context.tempo
        val settings = app.settings.current()
        val logs = app.db.dao().allBlockLogs().associateBy { it.key }
        val snoozes = loadSnoozes().filter { it.triggerAt.isAfter(now) }
        saveSnoozes(snoozes)
        val events = AlarmPlanner.upcoming(app.schedule(), settings, logs, snoozes, now, limit = WINDOW, horizonDays = 120)
        cancelAll()
        events.forEachIndexed { i, e -> schedule(BASE_CODE + i, e) }
        prefs.edit { putInt(KEY_COUNT, events.size) }
        events
    } }

    private fun pending(code: Int, event: AlarmEvent?, flags: Int): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE)
        event?.writeTo(intent)
        return PendingIntent.getBroadcast(context, code, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun schedule(code: Int, e: AlarmEvent) {
        val pi = pending(code, e, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val at = e.triggerMillis()
        if (!canScheduleExact()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            return
        }
        if (e.rings) {
            val show = PendingIntent.getActivity(
                context, SHOW_CODE, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelAll() {
        val n = maxOf(prefs.getInt(KEY_COUNT, WINDOW), WINDOW)
        for (i in 0 until n) {
            pending(BASE_CODE + i, null, PendingIntent.FLAG_NO_CREATE)?.let {
                am.cancel(it)
                it.cancel()
            }
        }
    }

    suspend fun snooze(event: AlarmEvent, minutes: Long = 5) {
        val at = LocalDateTime.now().plusMinutes(minutes).withSecond(0).withNano(0)
        val list = loadSnoozes().filterNot { it.blockKey == event.blockKey } +
            event.copy(type = AlarmType.SNOOZE, triggerAt = at)
        saveSnoozes(list)
        rescheduleAll()
    }

    suspend fun clearSnooze(blockKey: String) {
        saveSnoozes(loadSnoozes().filterNot { it.blockKey == blockKey })
    }

    /** Fires a ringing test alarm a few seconds from now. */
    fun scheduleTest(subject: String, topic: String, seconds: Long = 5) {
        val now = LocalDateTime.now()
        val e = AlarmEvent(
            AlarmType.TEST, LocalDate.now(), -1, subject, topic,
            LocalTime.now().withSecond(0).withNano(0), LocalTime.now().plusMinutes(60).withSecond(0).withNano(0),
            now.plusSeconds(seconds),
        )
        schedule(TEST_CODE, e)
    }

    private fun loadSnoozes(): List<AlarmEvent> = prefs.getStringSet(KEY_SNOOZES, emptySet()).orEmpty().mapNotNull { s ->
        runCatching {
            val p = s.split("|")
            AlarmEvent(
                AlarmType.SNOOZE, LocalDate.parse(p[0]), p[1].toInt(), p[2], p[3],
                LocalTime.parse(p[4]), LocalTime.parse(p[5]), LocalDateTime.parse(p[6]),
            )
        }.getOrNull()
    }

    private fun saveSnoozes(list: List<AlarmEvent>) = prefs.edit {
        putStringSet(
            KEY_SNOOZES,
            list.map { listOf(it.date, it.slotIndex, it.subject, it.topic.replace("|", "/"), it.start, it.end, it.triggerAt).joinToString("|") }
                .toSet(),
        )
    }

    companion object {
        private const val WINDOW = 16
        private const val BASE_CODE = 1000
        private const val SHOW_CODE = 900
        private const val TEST_CODE = 901
        private const val KEY_COUNT = "count"
        private const val KEY_SNOOZES = "snoozes"
    }
}
