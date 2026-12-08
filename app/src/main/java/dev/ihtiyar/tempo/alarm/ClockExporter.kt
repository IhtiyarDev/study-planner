package dev.ihtiyar.tempo.alarm

import android.content.Intent
import android.provider.AlarmClock
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.data.settings.AppSettings
import java.time.DayOfWeek
import java.time.LocalTime

enum class ClockKind { PRE, START, END }

/** One repeating alarm in the phone's own Clock app. */
data class ClockAlarm(
    val time: LocalTime,
    val days: List<DayOfWeek>,
    val subject: String,
    val label: String,
    val kind: ClockKind = ClockKind.START,
) {
    /** Identifies exactly what Tempo put into the Clock app (time, days and label). */
    val key: String get() = "${time}|${days.joinToString(",") { it.value.toString() }}|$label"
}

/** Clock-app labels; [pre] gets (subject, block start, heads-up length), the others (subject, start, end). */
class ClockLabels(
    val pre: (String, String, Int) -> String = { s, st, m -> "Tempo · $s $st · −$m" },
    val start: (String, String, String) -> String = { s, st, en -> "Tempo · $s $st–$en" },
    val end: (String, String, String) -> String = { s, _, en -> "Tempo · $s ■ $en" },
)

/**
 * Builds [AlarmClock.ACTION_SET_ALARM] intents so the study plan can be mirrored as weekly repeating
 * alarms in the system Clock app (Google Clock, Samsung Clock, …). It mirrors Tempo's own alarms:
 * every early alarm, the block start and (when on) the block end, following the per-subject settings.
 */
object ClockExporter {

    fun alarmsFor(
        period: Period,
        s: AppSettings,
        labels: ClockLabels = ClockLabels(),
        subjectName: (String) -> String,
    ): List<ClockAlarm> {
        val out = mutableListOf<ClockAlarm>()
        period.slots.forEachIndexed { i, slot ->
            if (slot.removed || slot.subject in s.mutedSubjects) return@forEachIndexed
            val days = DayOfWeek.entries.filter { d ->
                period.days[d.value.toString()]?.getOrNull(i)?.any { it.isNotBlank() } == true
            }
            if (days.isEmpty()) return@forEachIndexed
            // "Quiet Sunday": only one reminder, at the start of the day's first block.
            val loud = if (s.sundayQuiet) days - DayOfWeek.SUNDAY else days
            val startDays = if (s.sundayQuiet && i == 0 && DayOfWeek.SUNDAY in days) loud + DayOfWeek.SUNDAY else loud
            val name = subjectName(slot.subject)
            val start = LocalTime.parse(slot.start)
            val end = LocalTime.parse(slot.end)
            val leads = s.alarmLeadsFor(slot.subject)
            leads.filter { it > 0 }.sortedDescending().forEach { m ->
                val total = start.hour * 60 + start.minute - m
                // A heads-up before midnight rings on the previous day.
                val (t, d) = if (total >= 0) LocalTime.of(total / 60, total % 60) to loud
                else LocalTime.of((total + 1440) / 60, (total + 1440) % 60) to loud.map { it.minus(1) }
                if (d.isNotEmpty()) out += ClockAlarm(t, d.sorted(), slot.subject, labels.pre(name, slot.start, m), ClockKind.PRE)
            }
            if (0 in leads && startDays.isNotEmpty()) {
                out += ClockAlarm(start, startDays.sorted(), slot.subject, labels.start(name, slot.start, slot.end), ClockKind.START)
            }
            if (s.endRingFor(slot.subject) && loud.isNotEmpty()) {
                out += ClockAlarm(end, loud.sorted(), slot.subject, labels.end(name, slot.start, slot.end), ClockKind.END)
            }
        }
        // A block end that is also the next block's start would ring twice: keep only the start.
        val starts = out.filter { it.kind == ClockKind.START }
        return out.mapNotNull { a ->
            if (a.kind != ClockKind.END) return@mapNotNull a
            val clash = starts.filter { it.time == a.time }.flatMap { it.days }.toSet()
            val left = a.days - clash
            if (left.isEmpty()) null else a.copy(days = left)
        }.sortedBy { it.time }
    }

    fun intent(a: ClockAlarm, vibrate: Boolean): Intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
        putExtra(AlarmClock.EXTRA_HOUR, a.time.hour)
        putExtra(AlarmClock.EXTRA_MINUTES, a.time.minute)
        putExtra(AlarmClock.EXTRA_MESSAGE, a.label)
        putExtra(AlarmClock.EXTRA_DAYS, ArrayList(a.days.map { it.toCalendarDay() }))
        putExtra(AlarmClock.EXTRA_VIBRATE, vibrate)
        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    }

    /** java.time Monday=1…Sunday=7 → java.util.Calendar Sunday=1…Saturday=7. */
    private fun DayOfWeek.toCalendarDay(): Int = value % 7 + 1
}
