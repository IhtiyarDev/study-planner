package dev.ihtiyar.tempo.data.db

import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything the user created or recorded, as one JSON document. */
@Serializable
data class Backup(
    val app: String = "tempo",
    val version: Int = 1,
    val createdAt: String,
    val subjects: List<Subject>,
    val categories: List<Category>,
    val topics: List<Topic>,
    val cellEdits: List<CellEdit>,
    val slotTimes: List<SlotTime>,
    val blocks: List<CustomBlock>,
    val blockLogs: List<BlockLog>,
    val topicChecks: List<TopicCheck>,
    val exams: List<ExamScore>,
    val breaks: List<BreakPeriod> = emptyList(),
    val makeups: List<Makeup> = emptyList(),
    val periods: List<PeriodOverride> = emptyList(),
    val examTemplates: List<ExamTemplateRow> = emptyList(),
)

object BackupManager {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun export(db: TempoDatabase): String {
        val d = db.dao()
        val b = Backup(
            createdAt = java.time.LocalDateTime.now().withNano(0).toString(),
            subjects = d.allSubjects(), categories = d.allCategories(), topics = d.allTopics(),
            cellEdits = d.allCellEdits(), slotTimes = d.allSlotTimes(), blocks = d.allCustomBlocks(),
            blockLogs = d.allBlockLogs(), topicChecks = d.allTopicChecks(), exams = d.allExams(),
            breaks = d.allBreaks(), makeups = d.allMakeups(), periods = d.allPeriodOverrides(), examTemplates = d.allExamTemplates(),
        )
        return json.encodeToString(Backup.serializer(), b)
    }

    /** Replaces all user data with the backup. Throws if the file isn't a Tempo backup. */
    suspend fun import(db: TempoDatabase, text: String): Backup {
        val b = json.decodeFromString(Backup.serializer(), text)
        require(b.app == "tempo") { "Not a Tempo backup" }
        val d = db.dao()
        db.withTransaction {
            d.clearTopics(); d.clearCategories(); d.clearSubjects()
            d.clearCellEdits(); d.clearSlotTimes(); d.clearBlocks()
            d.clearLogs(); d.clearChecks(); d.clearExams(); d.clearBreaks(); d.clearMakeups(); d.clearPeriodOverrides(); d.clearExamTemplates()
            d.upsertSubjects(b.subjects); d.upsertCategories(b.categories); d.upsertTopics(b.topics)
            d.upsertCellEdits(b.cellEdits); d.upsertSlotTimes(b.slotTimes); d.upsertBlocks(b.blocks)
            d.upsertBlockLogs(b.blockLogs); d.upsertTopicChecks(b.topicChecks); d.upsertExams(b.exams)
            d.upsertBreaks(b.breaks); d.upsertMakeups(b.makeups); d.upsertPeriodOverrides(b.periods); d.upsertExamTemplates(b.examTemplates)
        }
        return b
    }
}
