package dev.ihtiyar.tempo.data.plan

import dev.ihtiyar.tempo.data.db.BreakPeriod
import dev.ihtiyar.tempo.data.db.CellEdit
import dev.ihtiyar.tempo.data.db.Makeup
import dev.ihtiyar.tempo.data.db.CustomBlock
import dev.ihtiyar.tempo.data.db.Category
import dev.ihtiyar.tempo.data.db.Subject
import dev.ihtiyar.tempo.data.db.Topic
import dev.ihtiyar.tempo.data.db.SlotTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Everything the user customized on top of the preset plan. */
data class CustomData(
    val subjects: List<Subject> = emptyList(),
    val categories: List<Category> = emptyList(),
    val topics: List<Topic> = emptyList(),
    val edits: List<CellEdit> = emptyList(),
    val slotTimes: List<SlotTime> = emptyList(),
    val blocks: List<CustomBlock> = emptyList(),
    val breaks: List<BreakPeriod> = emptyList(),
    val makeups: List<Makeup> = emptyList(),
    val periods: List<dev.ihtiyar.tempo.data.db.PeriodOverride> = emptyList(),
)

/** A period as the user sees it: plan or user-made, with edited title, dates and slots. */
data class EffPeriod(
    val period: Period,
    val start: LocalDate,
    val end: LocalDate,
    val title: String?,
    val custom: Boolean,
)

private val slotJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
fun encodeSlots(l: List<Slot>): String = slotJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(Slot.serializer()), l)
fun decodeSlots(s: String?): List<Slot>? = s?.let { runCatching { slotJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Slot.serializer()), it) }.getOrNull() }

/** Built-in subject ids, in display order. */
val PRESET_SUBJECTS = listOf("kpss", "english", "modeling", "project", "review")

/** Base slot index for user-added blocks (keeps block keys unique). */
const val CUSTOM_SLOT_BASE = 1000

fun dayBit(d: DayOfWeek) = 1 shl (d.value - 1)

/**
 * The effective schedule: the preset plan (optional) with the user's edits applied,
 * plus user-added weekly blocks, subjects and topics.
 */
class Schedule(
    val engine: PlanEngine,
    val custom: CustomData = CustomData(),
    val usePreset: Boolean = true,
    /** Days the whole built-in plan is moved (chosen at first launch: "start on…"). */
    val offsetDays: Long = 0,
) {
    private val edits = custom.edits.associateBy { listOf(it.periodId, it.weekday, it.slotIndex, it.week) }
    private val times = custom.slotTimes.associateBy { it.periodId to it.slotIndex }
    /** All subjects (built-in and user-made) by id, in display order. */
    val subjects: Map<String, Subject> = custom.subjects.associateBy { it.id }

    /** Last day that can have blocks, or null when weekly custom blocks repeat forever. */
    private val shiftBreaks = custom.breaks.filter { it.mode == "SHIFT" && !it.yearly }
        .map { LocalDate.parse(it.start) to LocalDate.parse(it.end) }

    /** Days the plan has been pushed back by "postpone" breaks that end before [date]. */
    fun shiftBefore(date: LocalDate): Long = shiftBreaks.filter { (_, e) -> e.isBefore(date) }
        .sumOf { (s, e) -> java.time.temporal.ChronoUnit.DAYS.between(s, e) + 1 }

    /** The day of the plan studied on calendar [date] (differs only after "postpone" breaks). */
    fun planDate(date: LocalDate): LocalDate = date.minusDays(shiftBefore(date))

    private val overrides = custom.periods.associateBy { it.id }

    /** Study days (Mon–Sat) the plan's topics are rotated by when it was moved to another weekday. */
    private val dayShift: Int = if (offsetDays % 7 == 0L) 0 else {
        fun idx(d: DayOfWeek) = if (d == DayOfWeek.SUNDAY) 0 else d.value - 1
        Math.floorMod(idx(engine.planStart.plusDays(offsetDays).dayOfWeek) - idx(engine.planStart.dayOfWeek), 6)
    }

    /**
     * The plan's weekday whose topics are studied on [weekday]. A plan moved from Tuesday to Thursday
     * starts with its first lesson on Thursday; Sunday stays the light day.
     */
    fun sourceDay(weekday: DayOfWeek): DayOfWeek =
        if (dayShift == 0 || weekday == DayOfWeek.SUNDAY) weekday else DayOfWeek.of(Math.floorMod(weekday.value - 1 - dayShift, 6) + 1)

    /** All periods (plan + user-made) with the user's edits, ordered by start date. */
    val periods: List<EffPeriod> = buildList {
        if (usePreset) engine.plan.periods.forEach { p ->
            val o = overrides[p.id]
            if (o?.deleted == true) return@forEach
            val (s, e) = engine.range(p)
            add(
                EffPeriod(
                    p.copy(subtitle = o?.subtitle ?: p.subtitle, slots = decodeSlots(o?.slots) ?: p.slots),
                    o?.start?.let(LocalDate::parse) ?: s.plusDays(offsetDays),
                    o?.end?.let(LocalDate::parse) ?: e.plusDays(offsetDays),
                    o?.title, false,
                ),
            )
        }
        custom.periods.filter { it.custom && !it.deleted && it.start != null && it.end != null }.forEach { o ->
            add(
                EffPeriod(
                    Period(o.id, o.title.orEmpty(), o.subtitle.orEmpty(), o.start!!, o.end!!, decodeSlots(o.slots).orEmpty(), emptyMap()),
                    LocalDate.parse(o.start), LocalDate.parse(o.end), o.title, true,
                ),
            )
        }
    }.sortedBy { it.start }

    private val byId = periods.associateBy { it.period.id }
    fun eff(p: Period): EffPeriod? = byId[p.id]
    fun effById(id: String): EffPeriod? = byId[id]

    /** Calendar first day of the plan. */
    val startDate: LocalDate get() = periods.firstOrNull()?.start ?: engine.planStart.plusDays(offsetDays)

    /** Calendar date range of a period. */
    fun range(p: Period): Pair<LocalDate, LocalDate> = eff(p)?.let { it.start to it.end } ?: engine.range(p)

    val end: LocalDate? =
        if (periods.isNotEmpty() && custom.blocks.none { it.periodId == null && it.date == null }) {
            periods.maxOf { it.end }.plusDays(shiftBreaks.sumOf { (s, e) -> java.time.temporal.ChronoUnit.DAYS.between(s, e) + 1 })
        } else null

    fun periodFor(date: LocalDate): Period? {
        val pd = planDate(date)
        return periods.firstOrNull { !pd.isBefore(it.start) && !pd.isAfter(it.end) }?.period
    }

    /** True between periods (e.g. the longBreak-service gap of the sample plan). */
    fun isGap(date: LocalDate): Boolean {
        if (periods.isEmpty()) return false
        val pd = planDate(date)
        return periodFor(date) == null && !pd.isBefore(periods.first().start) && !pd.isAfter(periods.maxOf { it.end })
    }

    /** Week 0..3 of [date] inside [period]: 7-day weeks for periods up to 5 weeks, otherwise four equal parts. */
    fun weekIndex(period: Period, date: LocalDate) = weekOf(period, planDate(date))

    /** Week index for a calendar date of the period's own range (no postponing applied). */
    fun weekOf(period: Period, date: LocalDate): Int {
        val (s, e) = range(period)
        val total = java.time.temporal.ChronoUnit.DAYS.between(s, e) + 1
        val pos = java.time.temporal.ChronoUnit.DAYS.between(s, date).coerceAtLeast(0)
        return if (total <= 35) (pos / 7).toInt().coerceIn(0, 3) else ((pos * 4) / total).toInt().coerceIn(0, 3)
    }

    /** The break covering [date], if any (yearly breaks match by month/day). */
    fun breakOn(date: LocalDate): BreakPeriod? = custom.breaks.firstOrNull { covers(it, date) }

    private fun covers(b: BreakPeriod, date: LocalDate): Boolean {
        val s = LocalDate.parse(b.start)
        val e = LocalDate.parse(b.end)
        if (!b.yearly) return !date.isBefore(s) && !date.isAfter(e)
        val md = date.monthValue * 100 + date.dayOfMonth
        val ms = s.monthValue * 100 + s.dayOfMonth
        val me = e.monthValue * 100 + e.dayOfMonth
        return if (ms <= me) md in ms..me else md >= ms || md <= me
    }

    fun slotTime(period: Period, i: Int): Pair<LocalTime, LocalTime> {
        @Suppress("NAME_SHADOWING") val period = eff(period)?.period ?: period
        times[period.id to i]?.let { return LocalTime.parse(it.start) to LocalTime.parse(it.end) }
        val s = period.slots[i]
        return LocalTime.parse(s.start) to LocalTime.parse(s.end)
    }

    fun hasTimeOverride(period: Period, i: Int) = times.containsKey(period.id to i)

    fun edit(period: Period, weekday: DayOfWeek, slot: Int, week: Int): CellEdit? =
        edits[listOf(period.id, weekday.value, slot, week)]

    /** Preset + custom blocks of [period] for a weekday/week; [date] is stamped on the blocks. */
    fun blocksFor(period: Period, weekday: DayOfWeek, week: Int, date: LocalDate, includeHidden: Boolean = false): List<Block> {
        @Suppress("NAME_SHADOWING") val period = eff(period)?.period ?: period
        val row = period.days[sourceDay(weekday).value.toString()].orEmpty()
        val preset = period.slots.indices.mapNotNull { i ->
            if (period.slots[i].removed) return@mapNotNull null
            val base = row.getOrNull(i)?.getOrNull(week).orEmpty()
            val eWeek = edit(period, weekday, i, week)
            val eAll = edit(period, weekday, i, -1)
            val topic = eWeek?.topic ?: eAll?.topic ?: base
            val subject = eWeek?.subject ?: eAll?.subject ?: period.slots[i].subject
            val hidden = (eWeek?.hidden == true) || (eWeek == null && eAll?.hidden == true)
            if (topic.isBlank() || (hidden && !includeHidden)) return@mapNotNull null
            val (st, en) = slotTime(period, i)
            val tid = when {
                eWeek?.topic != null -> eWeek.topicId
                eAll?.topic != null -> eAll.topicId
                else -> null
            }
            Block(date, i, subject, st, en, topic, week, period.id, hidden = hidden, topicId = tid)
        }
        val extra = custom.blocks
            .filter { it.date == null && (it.periodId == period.id || it.periodId == null) && it.days and dayBit(weekday) != 0 }
            .map { it.toBlock(date, week) }
        return (preset + extra).filter { it.subject in subjects }.sortedBy { it.start }
    }

    /** Effective blocks on a calendar day (nothing on break days). */
    fun blocksOn(date: LocalDate): List<Block> = if (breakOn(date) != null) emptyList() else underlyingBlocks(date)

    /** Blocks that would happen on [date] if it weren't a break day. */
    fun underlyingBlocks(date: LocalDate): List<Block> {
        val oneOff = custom.blocks.filter { it.date == date.toString() && it.subject in subjects }.map { it.toBlock(date, 0) }
        val weekly = custom.blocks
            .filter { it.date == null && it.periodId == null && it.days and dayBit(date.dayOfWeek) != 0 && it.subject in subjects }
            .map { it.toBlock(date, 0) }
        val p = periodFor(date)
        val inPeriod = if (p != null) {
            val pd = planDate(date)
            val weeklyIds = custom.blocks.filter { it.periodId == null }.map { it.id }.toSet()
            blocksFor(p, pd.dayOfWeek, weekOf(p, pd), date).filter { it.customId == null || it.customId !in weeklyIds }
        } else emptyList()
        return (inPeriod + weekly + oneOff).sortedBy { it.start }
    }

    /** True if this block's topic is the same in all four weeks (e.g. "Deneme", "10 kelime"). */
    fun isRepetitive(b: Block): Boolean {
        if (b.customId != null) return true
        val p = byId[b.periodId]?.period ?: return false
        val row = p.days[sourceDay(planDate(b.date).dayOfWeek).value.toString()]?.getOrNull(b.slotIndex) ?: return false
        return row.filter { it.isNotBlank() }.distinct().size <= 1
    }

    /** User-added blocks repeating every week (used for the weekly view when the preset is off). */
    fun weeklyBlocks(weekday: DayOfWeek, date: LocalDate): List<Block> = custom.blocks
        .filter { it.date == null && it.periodId == null && it.days and dayBit(weekday) != 0 && it.subject in subjects }
        .map { it.toBlock(date, 0) }
        .sortedBy { it.start }

    private fun CustomBlock.toBlock(date: LocalDate, week: Int) = Block(
        date = date,
        slotIndex = CUSTOM_SLOT_BASE + id.toInt(),
        subject = subject,
        start = LocalTime.parse(start),
        end = LocalTime.parse(end),
        topic = topic,
        week = week,
        periodId = periodId.orEmpty(),
        customId = id,
        topicId = topicId,
    )

    /**
     * All dated occurrences of blocks linked to a tick-list topic (finite: cells of periods and
     * one-off blocks; weekly blocks of a period are counted inside that period). Key = topic id.
     */
    val topicOccurrences: Map<String, List<Block>> by lazy {
        val linkedPeriods = (custom.edits.filter { it.topicId != null }.map { it.periodId } +
            custom.blocks.filter { it.topicId != null && it.periodId != null }.mapNotNull { it.periodId }).toSet()
        val out = mutableMapOf<String, MutableList<Block>>()
        periods.filter { it.period.id in linkedPeriods }.forEach { e ->
            var d = e.start
            while (!d.isAfter(e.end)) {
                blocksFor(e.period, d.dayOfWeek, weekOf(e.period, d), d).forEach { b ->
                    if (b.topicId != null && (b.customId == null || custom.blocks.firstOrNull { it.id == b.customId }?.periodId != null)) {
                        out.getOrPut(b.topicId) { mutableListOf() } += b
                    }
                }
                d = d.plusDays(1)
            }
        }
        custom.blocks.filter { it.topicId != null && it.date != null }.forEach { cb ->
            out.getOrPut(cb.topicId!!) { mutableListOf() } += cb.toBlock(LocalDate.parse(cb.date), 0)
        }
        out.mapValues { (_, v) -> v.sortedBy { it.startAt } }
    }

    /** Subjects in display order (alarm toggles, pickers, tick-list tabs). */
    val scheduleSubjects: List<String> get() = custom.subjects.map { it.id }
    val topicSubjects: List<String> get() = scheduleSubjects

    fun categoriesOf(subject: String): List<Category> = custom.categories.filter { it.subject == subject }

    fun topicsIn(categoryId: String): List<Topic> = custom.topics.filter { it.categoryId == categoryId }

    fun allTopics(subject: String): List<Topic> = custom.topics.filter { it.subject == subject }

    fun topic(id: String): Topic? = custom.topics.firstOrNull { it.id == id }

    /** Best-effort link from a schedule cell to a tick-list item (user data first, then plan). */
    fun matchTopic(subject: String, text: String): Pair<String, Topic>? {
        val n = text.trim().lowercase(java.util.Locale.forLanguageTag("tr"))
        if (n.length < 4) return null
        val list = allTopics(subject)
        val hit = list.firstOrNull { it.name.lowercase(java.util.Locale.forLanguageTag("tr")) == n }
            ?: list.firstOrNull {
                val m = it.name.lowercase(java.util.Locale.forLanguageTag("tr"))
                m.startsWith(n) || n.startsWith(m)
            } ?: return null
        val cat = custom.categories.firstOrNull { it.id == hit.categoryId }?.title.orEmpty()
        return cat to hit
    }
}
