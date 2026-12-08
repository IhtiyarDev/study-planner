package dev.ihtiyar.tempo.data.plan

import android.content.Context
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** A concrete study block on a specific date. */
data class Block(
    val date: LocalDate,
    val slotIndex: Int,
    val subject: String,
    val start: LocalTime,
    val end: LocalTime,
    val topic: String,
    val week: Int,
    val periodId: String,
    /** Hidden by the user (only returned when explicitly requested). */
    val hidden: Boolean = false,
    /** Id of a user-added block, null for plan blocks. */
    val customId: Long? = null,
    /** Linked tick-list topic, if the topic was picked from the list. */
    val topicId: String? = null,
) {
    val key: String get() = blockKey(date, slotIndex)
    val minutes: Int get() = ChronoUnit.MINUTES.between(start, end).toInt()
    val startAt: LocalDateTime get() = date.atTime(start)
    val endAt: LocalDateTime get() = date.atTime(end)
}

fun blockKey(date: LocalDate, slotIndex: Int) = "${date}#$slotIndex"

/** Pure, stateless queries over the plan. */
class PlanEngine(val plan: Plan) {

    private val periodRanges = plan.periods.map { LocalDate.parse(it.start) to LocalDate.parse(it.end) }
    val planStart: LocalDate = LocalDate.parse(plan.start)
    val planEnd: LocalDate = LocalDate.parse(plan.end)
    val longBreakStart: LocalDate = LocalDate.parse(plan.longBreak.start)
    val longBreakEnd: LocalDate = LocalDate.parse(plan.longBreak.end)

    private val topicIndex: Map<String, List<Pair<TopicGroup, TopicItem>>> =
        plan.topics.associate { st -> st.subject to st.groups.flatMap { g -> g.items.map { g to it } } }

    fun periodIndexFor(date: LocalDate): Int =
        periodRanges.indexOfFirst { (s, e) -> !date.isBefore(s) && !date.isAfter(e) }

    fun periodFor(date: LocalDate): Period? = periodIndexFor(date).takeIf { it >= 0 }?.let { plan.periods[it] }

    fun range(period: Period): Pair<LocalDate, LocalDate> = periodRanges[plan.periods.indexOf(period)]

    /**
     * Week index 0..3: 7-day weeks from the period's first day for periods up to 5 weeks,
     * otherwise four equal parts (same rule as [Schedule.weekOf]).
     */
    fun weekIndex(period: Period, date: LocalDate): Int {
        val (s, e) = range(period)
        val total = ChronoUnit.DAYS.between(s, e) + 1
        val pos = ChronoUnit.DAYS.between(s, date).coerceAtLeast(0)
        return if (total <= 35) (pos / 7).toInt().coerceIn(0, 3) else ((pos * 4) / total).toInt().coerceIn(0, 3)
    }

    fun isLongBreakGap(date: LocalDate) = periodFor(date) == null && !date.isBefore(planStart) && !date.isAfter(planEnd)

    /** Blocks for [period] on [weekday] in week [week]; free slots are skipped. */
    fun blocksFor(period: Period, weekday: DayOfWeek, week: Int, date: LocalDate): List<Block> {
        val row = period.days[weekday.value.toString()] ?: return emptyList()
        return period.slots.mapIndexedNotNull { i, slot ->
            val topic = row.getOrNull(i)?.getOrNull(week).orEmpty()
            if (topic.isBlank()) null else Block(
                date = date,
                slotIndex = i,
                subject = slot.subject,
                start = LocalTime.parse(slot.start),
                end = LocalTime.parse(slot.end),
                topic = topic,
                week = week,
                periodId = period.id,
            )
        }
    }

    fun blocksOn(date: LocalDate): List<Block> {
        val p = periodFor(date) ?: return emptyList()
        return blocksFor(p, date.dayOfWeek, weekIndex(p, date), date)
    }

    fun subjectColor(id: String): Long =
        (plan.subjects.firstOrNull { it.id == id }?.color ?: "#475569").removePrefix("#").toLong(16) or 0xFF000000

    fun allTopicItems(subject: String): List<TopicItem> = topicIndex[subject].orEmpty().map { it.second }

    /** Best-effort link from a schedule cell (e.g. "Temel kavramlar") to a checklist item. */
    fun matchTopic(subject: String, text: String): Pair<TopicGroup, TopicItem>? {
        val needle = text.normalized()
        if (needle.length < 4) return null
        val candidates = topicIndex[subject].orEmpty()
        return candidates.firstOrNull { (_, item) -> item.name.normalized() == needle }
            ?: candidates.firstOrNull { (_, item) ->
                val n = item.name.normalized()
                n.startsWith(needle) || needle.startsWith(n)
            }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): PlanEngine = PlanEngine(json.decodeFromString(Plan.serializer(), text))

        fun load(context: Context): PlanEngine =
            context.assets.open("plan.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }

        private fun String.normalized() = lowercase(java.util.Locale.forLanguageTag("tr"))
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
