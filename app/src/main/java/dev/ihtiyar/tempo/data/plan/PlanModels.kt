package dev.ihtiyar.tempo.data.plan

import kotlinx.serialization.Serializable

/** Root of `assets/plan.json`, the built-in sample plan. */
@Serializable
data class Plan(
    val version: Int,
    val title: String,
    val start: String,
    val end: String,
    val subjects: List<SubjectDef>,
    val longBreak: LongBreak,
    val periods: List<Period>,
    val topics: List<SubjectTopics>,
)

@Serializable
data class SubjectDef(val id: String, val color: String)

@Serializable
data class LongBreak(val start: String, val end: String, val notes: List<LongBreakNote>)

@Serializable
data class LongBreakNote(val subject: String, val text: String)

/**
 * A schedule period (one month or a multi-month phase) with fixed daily time slots.
 * [days] maps ISO weekday ("1" = Monday … "7" = Sunday) to one entry per slot,
 * each entry holding the topic for week 1..4 (empty string = free).
 */
@Serializable
data class Period(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val start: String,
    val end: String,
    val slots: List<Slot>,
    val days: Map<String, List<List<String>>>,
)

@Serializable
data class Slot(val subject: String, val start: String, val end: String, val removed: Boolean = false)

@Serializable
data class SubjectTopics(
    val subject: String,
    val groups: List<TopicGroup>,
    val note: String? = null,
)

@Serializable
data class TopicGroup(
    val id: String,
    val title: String,
    val questions: Int? = null,
    val items: List<TopicItem>,
)

@Serializable
data class TopicItem(
    val id: String,
    val name: String,
    val sub: String = "",
    val meta: String? = null,
    /** "python_viz" → item carries a second check box (physics integration rule). */
    val extra: String? = null,
)
