package dev.ihtiyar.tempo.data.plan

import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import java.time.LocalDate
import java.time.LocalDateTime

enum class MakeupReason { MISSED, SKIPPED, BREAK }

/** Effective state of a missed topic. AUTO = repeating topic, skipped automatically (still listed). */
enum class MakeupState { PENDING, PLANNED, DONE, SKIPPED, AUTO }

data class MakeupItem(
    val source: Block,
    val reason: MakeupReason,
    val breakName: String?,
    val state: MakeupState,
    val targetDate: LocalDate?,
    val targetSlot: Int?,
    /** The planned make-up session itself was missed (it came back to the list). */
    val missedAgain: Boolean,
    val missedCount: Int,
) {
    val key: String get() = source.key
    val targetKey: String? get() = if (targetDate != null && targetSlot != null) blockKey(targetDate, targetSlot) else null
}

data class SkippedBreak(val name: String, val start: LocalDate, val end: LocalDate, val topics: Int)

data class MakeupData(
    val items: List<MakeupItem> = emptyList(),
    val skippedBreaks: List<SkippedBreak> = emptyList(),
) {
    val pending get() = items.filter { it.state == MakeupState.PENDING }
    val planned get() = items.filter { it.state == MakeupState.PLANNED }
    val skipped get() = items.filter { it.state == MakeupState.SKIPPED || it.state == MakeupState.AUTO }
    private val byTarget = planned.groupBy { it.targetKey }
    fun plannedFor(b: Block): List<MakeupItem> = byTarget[b.key].orEmpty()
}

/**
 * Derives the make-up list from the schedule, the block log and the user's stored decisions.
 * Nothing is stored except decisions, so editing a break or marking a block done later
 * automatically updates the list.
 */
object Makeups {
    /** A block counts as missed this long after it ended without being marked. */
    const val GRACE_MINUTES = 60L

    fun compute(schedule: Schedule, logs: Map<String, BlockLog>, now: LocalDateTime, since: LocalDate): MakeupData {
        val today = now.toLocalDate()
        val decisions = schedule.custom.makeups.associateBy { it.key }
        val items = mutableListOf<MakeupItem>()
        val skippedBreaks = mutableMapOf<Long, SkippedBreak>()
        val futureBreakEnd = schedule.custom.breaks.filter { it.mode == "MAKEUP" && !it.yearly }
            .maxOfOrNull { LocalDate.parse(it.end) }?.coerceAtMost(today.plusDays(400)) ?: today
        val last = maxOf(today, futureBreakEnd)
        var d = since
        while (!d.isAfter(last)) {
            val br = schedule.breakOn(d)
            if (br != null) {
                val under = schedule.underlyingBlocks(d).filter { it.customId == null || !isOneOff(schedule, it) }
                when {
                    br.mode == "MAKEUP" && !br.yearly -> under.forEach { items += item(schedule, it, MakeupReason.BREAK, br.name, decisions, now) }
                    br.mode == "SHIFT" && !br.yearly -> Unit
                    else -> if (under.isNotEmpty()) {
                        val prev = skippedBreaks[br.id]
                        skippedBreaks[br.id] = SkippedBreak(br.name, LocalDate.parse(br.start), LocalDate.parse(br.end), (prev?.topics ?: 0) + under.size)
                    }
                }
            } else if (!d.isAfter(today)) {
                for (b in schedule.blocksOn(d)) {
                    if (b.customId != null && isOneOff(schedule, b)) continue
                    val st = logs[b.key]?.status
                    val reason = when {
                        st == BlockStatus.SKIPPED -> MakeupReason.SKIPPED
                        // Started but never marked done counts as missed too.
                        (st == null || st == BlockStatus.STARTED) && now.isAfter(b.endAt.plusMinutes(GRACE_MINUTES)) -> MakeupReason.MISSED
                        else -> null
                    } ?: continue
                    items += item(schedule, b, reason, null, decisions, now)
                }
            }
            d = d.plusDays(1)
        }
        return MakeupData(items.sortedBy { it.source.startAt }, skippedBreaks.values.sortedBy { it.start })
    }

    private fun isOneOff(s: Schedule, b: Block) = s.custom.blocks.firstOrNull { it.id == b.customId }?.date != null

    private fun item(
        s: Schedule,
        b: Block,
        reason: MakeupReason,
        breakName: String?,
        decisions: Map<String, dev.ihtiyar.tempo.data.db.Makeup>,
        now: LocalDateTime,
    ): MakeupItem {
        val dec = decisions[b.key]
        var state = when (dec?.state) {
            "PLANNED" -> MakeupState.PLANNED
            "DONE" -> MakeupState.DONE
            "SKIPPED" -> MakeupState.SKIPPED
            "PENDING" -> MakeupState.PENDING
            else -> if (s.isRepetitive(b)) MakeupState.AUTO else MakeupState.PENDING
        }
        val tDate = dec?.targetDate?.let(LocalDate::parse)
        var missedAgain = false
        if (state == MakeupState.PLANNED && tDate != null) {
            val target = s.blocksOn(tDate).firstOrNull { it.slotIndex == dec.targetSlot }
            val passed = target?.let { now.isAfter(it.endAt.plusMinutes(GRACE_MINUTES)) } ?: tDate.isBefore(now.toLocalDate())
            // Target vanished (block deleted/hidden/break) or its time passed without being done → back to the list.
            if (target == null || passed) {
                state = MakeupState.PENDING
                missedAgain = passed
            }
        }
        return MakeupItem(b, reason, breakName, state, tDate, dec?.targetSlot, missedAgain, (dec?.missedCount ?: 0) + if (missedAgain) 1 else 0)
    }

    /** The next block of the same subject after [from] that doesn't already host a make-up. */
    fun nextSlotFor(schedule: Schedule, subject: String, from: LocalDateTime, taken: Set<String>, horizonDays: Long = 120): Block? {
        var d = from.toLocalDate()
        val endDay = d.plusDays(horizonDays)
        while (!d.isAfter(endDay)) {
            val hit = schedule.blocksOn(d).firstOrNull { it.subject == subject && it.startAt.isAfter(from) && it.key !in taken }
            if (hit != null) return hit
            d = d.plusDays(1)
        }
        return null
    }
}
