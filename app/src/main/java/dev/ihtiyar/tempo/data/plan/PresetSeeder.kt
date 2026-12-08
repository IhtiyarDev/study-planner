package dev.ihtiyar.tempo.data.plan

import dev.ihtiyar.tempo.data.db.Category
import dev.ihtiyar.tempo.data.db.Subject
import dev.ihtiyar.tempo.data.db.TempoDao
import dev.ihtiyar.tempo.data.db.Topic

/**
 * Copies the built-in plan's subjects, sub-categories and topics into the database so that
 * every one of them can be renamed, edited, re-ordered or deleted like the user's own.
 * Only missing rows are inserted, so running it again restores deleted built-ins without
 * touching edits.
 */
object PresetSeeder {
    val COLORS = mapOf(
        "kpss" to 0xFF2B4AD6, "english" to 0xFF0E7C66, "modeling" to 0xFFBE185D,
        "project" to 0xFF6D3FC0, "review" to 0xFF475569,
    )

    fun categoryId(subject: String, group: TopicGroup) = if (group.id == "all" || group.id.isEmpty()) "$subject.all" else "$subject.${group.id}"

    /** Built-in subjects, categories and topics as rows (also used by tests and previews). */
    fun content(engine: PlanEngine): CustomData {
        val notes = engine.plan.topics.associate { it.subject to it.note }
        val subjects = PRESET_SUBJECTS.mapIndexed { i, id -> Subject(id, null, COLORS.getValue(id), i, notes[id]) }
        val categories = mutableListOf<Category>()
        val topics = mutableListOf<Topic>()
        engine.plan.topics.forEach { st ->
            st.groups.forEachIndexed { gi, g ->
                val cid = categoryId(st.subject, g)
                categories += Category(cid, st.subject, g.title, g.questions, gi)
                g.items.forEachIndexed { ti, item ->
                    val parts = item.meta?.split(" · ").orEmpty()
                    val (duration, timeframe) = when (parts.size) {
                        0 -> "" to ""
                        1 -> "" to parts[0]
                        else -> parts[0] to parts.drop(1).joinToString(" · ")
                    }
                    topics += Topic(
                        id = item.id, subject = st.subject, categoryId = cid, name = item.name, details = item.sub,
                        duration = duration, timeframe = timeframe,
                        extraLabel = null,
                        position = ti,
                    )
                }
            }
        }
        // A main list for the subjects without built-in topics too, so topics can be added there.
        categories += Category("project.all", "project", "", null, 0)
        categories += Category("review.all", "review", "", null, 0)
        return CustomData(subjects = subjects, categories = categories, topics = topics)
    }

    suspend fun seed(dao: TempoDao, engine: PlanEngine) {
        val c = content(engine)
        dao.insertSubjectsIfMissing(c.subjects)
        val categories = c.categories
        val topics = c.topics
        dao.insertCategoriesIfMissing(categories)
        dao.insertTopicsIfMissing(topics)
        // Topics migrated from v1 whose category id didn't exist yet: attach to the subject's first list.
        dao.allSubjects().forEach { s ->
            dao.allCategories().firstOrNull { it.subject == s.id }?.let { dao.adoptOrphanTopics(s.id, it.id) }
        }
    }
}
