package dev.ihtiyar.tempo.alarm

import android.content.Intent
import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.data.plan.Schedule
import dev.ihtiyar.tempo.data.settings.AppSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class AlarmType {
    /** "Starts in N minutes" heads-up notification. */
    PRE,

    /** Full-screen ringing alarm at block start. */
    START,

    /** Snoozed START. */
    SNOOZE,

    /** Block finished → break (notification). */
    END,

    /** Block finished, as a ringing alarm. */
    END_RING,

    /** Quiet Sunday reminder (plain notification). */
    QUIET,

    /** Manual test from settings. */
    TEST,

    /** Evening digest of missed / pending make-up topics. */
    SUMMARY,

    /** Evening before a long break ends. */
    RETURN,
}

data class AlarmEvent(
    val type: AlarmType,
    val date: LocalDate,
    val slotIndex: Int,
    val subject: String,
    val topic: String,
    val start: LocalTime,
    val end: LocalTime,
    val triggerAt: LocalDateTime,
) {
    val rings: Boolean get() = type == AlarmType.START || type == AlarmType.SNOOZE || type == AlarmType.TEST || type == AlarmType.END_RING

    /** Minutes this alarm rings before its block starts (0 = at the start). */
    val leadMinutes: Int get() = java.time.Duration.between(triggerAt, date.atTime(start)).toMinutes().toInt().coerceAtLeast(0)
    val blockKey: String get() = dev.ihtiyar.tempo.data.plan.blockKey(date, slotIndex)
    fun triggerMillis(zone: ZoneId = ZoneId.systemDefault()) = triggerAt.atZone(zone).toInstant().toEpochMilli()

    fun writeTo(intent: Intent): Intent {
        val e = this
        return intent
            .putExtra(X_TYPE, e.type.name)
            .putExtra(X_DATE, e.date.toString())
            .putExtra(X_SLOT, e.slotIndex)
            .putExtra(X_SUBJECT, e.subject)
            .putExtra(X_TOPIC, e.topic)
            .putExtra(X_START, e.start.toString())
            .putExtra(X_END, e.end.toString())
            .putExtra(X_TRIGGER, e.triggerAt.toString())
    }

    companion object {
        private const val X_TYPE = "ev_type"
        private const val X_DATE = "ev_date"
        private const val X_SLOT = "ev_slot"
        private const val X_SUBJECT = "ev_subject"
        private const val X_TOPIC = "ev_topic"
        private const val X_START = "ev_start"
        private const val X_END = "ev_end"
        private const val X_TRIGGER = "ev_trigger"

        fun from(intent: Intent?): AlarmEvent? {
            intent ?: return null
            return runCatching {
                AlarmEvent(
                    type = AlarmType.valueOf(intent.getStringExtra(X_TYPE)!!),
                    date = LocalDate.parse(intent.getStringExtra(X_DATE)),
                    slotIndex = intent.getIntExtra(X_SLOT, 0),
                    subject = intent.getStringExtra(X_SUBJECT)!!,
                    topic = intent.getStringExtra(X_TOPIC).orEmpty(),
                    start = LocalTime.parse(intent.getStringExtra(X_START)),
                    end = LocalTime.parse(intent.getStringExtra(X_END)),
                    triggerAt = LocalDateTime.parse(intent.getStringExtra(X_TRIGGER)),
                )
            }.getOrNull()
        }

        fun of(type: AlarmType, b: Block, at: LocalDateTime) =
            AlarmEvent(type, b.date, b.slotIndex, b.subject, b.topic, b.start, b.end, at)
    }
}

/** Pure computation of the next alarm events (unit-testable, no Android services). */
object AlarmPlanner {
    fun eventsFor(schedule: Schedule, s: AppSettings, blocks: List<Block>, logs: Map<String, BlockLog>): List<AlarmEvent> {
        if (blocks.isEmpty() || (!s.alarmsEnabled && !s.notificationsEnabled)) return emptyList()
        val date = blocks.first().date
        if (date.dayOfWeek == DayOfWeek.SUNDAY && s.sundayQuiet) {
            val first = blocks.first()
            return listOf(AlarmEvent.of(AlarmType.QUIET, first, first.startAt))
        }
        val out = mutableListOf<AlarmEvent>()
        for (b in blocks) {
            val st = logs[b.key]?.status
            if (st == BlockStatus.DONE || st == BlockStatus.SKIPPED) continue
            val notify = s.notificationsEnabled && b.subject !in s.notifyMutedSubjects
            val alarm = s.alarmsEnabled && b.subject !in s.mutedSubjects
            // A started block needs no more "starts soon" warnings.
            if (st == null) {
                val leads = if (alarm) s.alarmLeadsFor(b.subject) else emptySet()
                leads.forEach { m -> out += AlarmEvent.of(AlarmType.START, b, b.startAt.minusMinutes(m.toLong())) }
                // A heads-up at the same minute as a ringing alarm would only repeat it.
                if (notify) s.alertsFor(b.subject).filter { it !in leads }.forEach { m ->
                    out += AlarmEvent.of(AlarmType.PRE, b, b.startAt.minusMinutes(m.toLong()))
                }
            }
            when {
                alarm && s.endRingFor(b.subject) -> out += AlarmEvent.of(AlarmType.END_RING, b, b.endAt)
                notify && s.endAlarm -> out += AlarmEvent.of(AlarmType.END, b, b.endAt)
            }
        }
        // A block end that is also another block's ringing start would ring twice: the end becomes a notification.
        val starts = out.filter { it.type == AlarmType.START }.map { it.triggerAt }.toSet()
        return out.map { if (it.type == AlarmType.END_RING && it.triggerAt in starts) it.copy(type = AlarmType.END) else it }
    }

    fun upcoming(
        schedule: Schedule,
        s: AppSettings,
        logs: Map<String, BlockLog>,
        snoozes: List<AlarmEvent>,
        now: LocalDateTime,
        limit: Int = 16,
        horizonDays: Long = 400,
    ): List<AlarmEvent> {
        val out = mutableListOf<AlarmEvent>()
        out += snoozes.filter { it.triggerAt.isAfter(now) }
        var day = now.toLocalDate()
        val last = schedule.end?.let { minOf(it, day.plusDays(horizonDays)) } ?: day.plusDays(horizonDays)
        while (!day.isAfter(last) && out.size < limit + snoozes.size) {
            out += eventsFor(schedule, s, schedule.blocksOn(day), logs).filter { it.triggerAt.isAfter(now) }
            day = day.plusDays(1)
        }
        if (s.eveningSummary) {
            val t = runCatching { java.time.LocalTime.parse(s.summaryTime) }.getOrDefault(java.time.LocalTime.of(21, 0))
            var at = now.toLocalDate().atTime(t)
            if (!at.isAfter(now)) at = at.plusDays(1)
            out += AlarmEvent(AlarmType.SUMMARY, at.toLocalDate(), -1, "review", "", t, t, at)
        }
        if (s.breakReminder) {
            schedule.custom.breaks.filter { !it.yearly }.forEach { b ->
                val st = LocalDate.parse(b.start)
                val en = LocalDate.parse(b.end)
                if (java.time.temporal.ChronoUnit.DAYS.between(st, en) >= 3) {
                    val at = en.atTime(20, 0)
                    if (at.isAfter(now)) out += AlarmEvent(AlarmType.RETURN, en.plusDays(1), -1, "review", b.name, java.time.LocalTime.of(20, 0), java.time.LocalTime.of(20, 0), at)
                }
            }
        }
        return out.sortedBy { it.triggerAt }.take(limit)
    }
}
