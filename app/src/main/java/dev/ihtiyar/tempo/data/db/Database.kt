package dev.ihtiyar.tempo.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

enum class BlockStatus { STARTED, DONE, SKIPPED }

/** What happened to a study block on a given day. Key = "yyyy-MM-dd#slot". */
@Entity(tableName = "block_log")
@kotlinx.serialization.Serializable
data class BlockLog(
    @PrimaryKey val key: String,
    val date: String,
    val slotIndex: Int,
    val subject: String,
    val status: BlockStatus?,
    val minutes: Int,
    val snoozeCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "topic_check")
@kotlinx.serialization.Serializable
data class TopicCheck(
    @PrimaryKey val topicId: String,
    val done: Boolean,
    val extraDone: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "exam_score")
@kotlinx.serialization.Serializable
data class ExamScore(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val net: Double,
    val note: String = "",
    /** Exam template (null for old net-only entries). */
    val templateId: String? = null,
    /** Publisher / mock name. */
    val title: String = "",
    /** AYT score type (SAY, EA…) */
    val field: String? = null,
    /** KPSS level used for the score estimate. */
    val level: String? = null,
    /** JSON list of [dev.ihtiyar.tempo.data.exam.ExamResult]. */
    val results: String? = null,
)

/** A user-edited built-in or a user-made exam template (JSON of ExamTemplate). */
@Entity(tableName = "exam_template")
@kotlinx.serialization.Serializable
data class ExamTemplateRow(
    @PrimaryKey val id: String,
    val json: String,
    val deleted: Boolean = false,
)

/**
 * A subject (built-in or user-created). [name] null → use the localized built-in name.
 * Built-in ids: kpss, english, physics, engineering, blender, review. User ids start with "c:".
 */
@Entity(tableName = "subject")
@kotlinx.serialization.Serializable
data class Subject(
    @PrimaryKey val id: String,
    val name: String?,
    val color: Long,
    val position: Int,
    val note: String? = null,
)

/** Sub-category of a subject's tick list (e.g. KPSS → Matematik). */
@Entity(tableName = "category")
@kotlinx.serialization.Serializable
data class Category(
    @PrimaryKey val id: String,
    val subject: String,
    val title: String,
    val questions: Int? = null,
    val position: Int,
)

/** One tick-list item. [extraLabel] adds a second check box (e.g. "Python görselleştirme"). */
@Entity(tableName = "topic")
@kotlinx.serialization.Serializable
data class Topic(
    @PrimaryKey val id: String,
    val subject: String,
    val categoryId: String,
    val name: String,
    val details: String = "",
    val duration: String = "",
    val timeframe: String = "",
    val extraLabel: String? = null,
    val position: Int,
)

/**
 * Edit of one cell of the preset schedule. [week] = -1 applies to every week of the period.
 * Null fields keep the plan's value; [hidden] removes the block.
 */
@Entity(tableName = "cell_edit", primaryKeys = ["periodId", "weekday", "slotIndex", "week"])
@kotlinx.serialization.Serializable
data class CellEdit(
    val periodId: String,
    val weekday: Int,
    val slotIndex: Int,
    val week: Int,
    val topic: String? = null,
    val subject: String? = null,
    val hidden: Boolean = false,
    /** Tick-list topic picked for this cell (enables the "topic finished?" prompt and n/N progress). */
    val topicId: String? = null,
)

/** New start/end time for a slot of a preset period. */
@Entity(tableName = "slot_time", primaryKeys = ["periodId", "slotIndex"])
@kotlinx.serialization.Serializable
data class SlotTime(val periodId: String, val slotIndex: Int, val start: String, val end: String)

/** User-added weekly block. [periodId] null → every week, regardless of plan period. */
@Entity(tableName = "custom_block")
@kotlinx.serialization.Serializable
data class CustomBlock(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val topic: String,
    /** Bit mask of ISO weekdays: bit 0 = Monday … bit 6 = Sunday. */
    val days: Int,
    val start: String,
    val end: String,
    val periodId: String? = null,
    /** One-off block on this ISO date (e.g. a make-up session); [days]/[periodId] are ignored. */
    val date: String? = null,
    val topicId: String? = null,
)

/** A break (holiday, illness, a long trip…): no blocks or alarms on these days. */
@Entity(tableName = "break_period")
@kotlinx.serialization.Serializable
data class BreakPeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val start: String,
    /** Inclusive; equal to [start] for a single day. */
    val end: String,
    /** SKIP (topics are dropped), MAKEUP (topics go to the make-up list), SHIFT (plan moves later). */
    val mode: String = "MAKEUP",
    /** Repeats on the same month/day every year (always behaves like SKIP). */
    val yearly: Boolean = false,
    val note: String = "",
)

/**
 * The user's decision about a missed topic. Key = source block key ("yyyy-MM-dd#slot").
 * state: PENDING, PLANNED, DONE, SKIPPED. A PLANNED item points at a target block.
 */
@Entity(tableName = "makeup")
@kotlinx.serialization.Serializable
data class Makeup(
    @PrimaryKey val key: String,
    val state: String,
    val targetDate: String? = null,
    val targetSlot: Int? = null,
    val missedCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * Edits to a plan period, or a whole user-made period ([custom] = true). Null fields keep the plan's value.
 * [slots] is a JSON list of [dev.ihtiyar.tempo.data.plan.Slot] (indexes are stable; removed slots are flagged).
 */
@Entity(tableName = "period_override")
@kotlinx.serialization.Serializable
data class PeriodOverride(
    @PrimaryKey val id: String,
    val title: String? = null,
    val subtitle: String? = null,
    val start: String? = null,
    val end: String? = null,
    val deleted: Boolean = false,
    val slots: String? = null,
    val custom: Boolean = false,
)

@Dao
interface TempoDao {
    @Query("SELECT * FROM subject ORDER BY position, id")
    fun subjects(): Flow<List<Subject>>

    @Query("SELECT * FROM subject ORDER BY position, id")
    suspend fun allSubjects(): List<Subject>

    @Upsert
    suspend fun upsertSubject(s: Subject)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubjectsIfMissing(s: List<Subject>)

    @Query("DELETE FROM subject WHERE id = :id")
    suspend fun deleteSubject(id: String)

    @Query("SELECT * FROM category ORDER BY position, id")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM category ORDER BY position, id")
    suspend fun allCategories(): List<Category>

    @Upsert
    suspend fun upsertCategory(c: Category)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIfMissing(c: List<Category>)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Query("DELETE FROM category WHERE subject = :subject")
    suspend fun deleteCategoriesOf(subject: String)

    @Query("SELECT * FROM topic ORDER BY position, id")
    fun topics(): Flow<List<Topic>>

    @Query("SELECT * FROM topic ORDER BY position, id")
    suspend fun allTopics(): List<Topic>

    @Upsert
    suspend fun upsertTopic(t: Topic)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTopicsIfMissing(t: List<Topic>)

    @Query("DELETE FROM topic WHERE id = :id")
    suspend fun deleteTopic(id: String)

    @Query("DELETE FROM topic WHERE categoryId = :categoryId")
    suspend fun deleteTopicsOfCategory(categoryId: String)

    @Query("DELETE FROM topic WHERE subject = :subject")
    suspend fun deleteTopicsOf(subject: String)

    @Query("DELETE FROM custom_block WHERE subject = :subject")
    suspend fun deleteBlocksOf(subject: String)

    @Query("UPDATE topic SET categoryId = :categoryId WHERE subject = :subject AND categoryId NOT IN (SELECT id FROM category)")
    suspend fun adoptOrphanTopics(subject: String, categoryId: String)

    @Query("DELETE FROM subject")
    suspend fun clearSubjects()

    @Query("DELETE FROM category")
    suspend fun clearCategories()

    @Query("DELETE FROM topic")
    suspend fun clearTopics()

    @Upsert
    suspend fun upsertExam(score: ExamScore)

    @Query("SELECT * FROM exam_template") fun examTemplates(): Flow<List<ExamTemplateRow>>
    @Query("SELECT * FROM exam_template") suspend fun allExamTemplates(): List<ExamTemplateRow>
    @Upsert suspend fun upsertExamTemplate(t: ExamTemplateRow)
    @Upsert suspend fun upsertExamTemplates(l: List<ExamTemplateRow>)
    @Query("DELETE FROM exam_template WHERE id = :id") suspend fun deleteExamTemplate(id: String)
    @Query("DELETE FROM exam_template") suspend fun clearExamTemplates()

    @Query("SELECT * FROM period_override") fun periodOverrides(): Flow<List<PeriodOverride>>
    @Query("SELECT * FROM period_override") suspend fun allPeriodOverrides(): List<PeriodOverride>
    @Upsert suspend fun upsertPeriodOverrides(l: List<PeriodOverride>)
    @Query("DELETE FROM period_override") suspend fun clearPeriodOverrides()

    @Query("SELECT * FROM break_period ORDER BY start")
    fun breaks(): Flow<List<BreakPeriod>>
    @Query("SELECT * FROM break_period ORDER BY start")
    suspend fun allBreaks(): List<BreakPeriod>
    @Upsert suspend fun upsertBreak(b: BreakPeriod): Long
    @Query("DELETE FROM break_period WHERE id = :id") suspend fun deleteBreak(id: Long)
    @Query("DELETE FROM break_period") suspend fun clearBreaks()
    @Upsert suspend fun upsertBreaks(l: List<BreakPeriod>)

    @Query("SELECT * FROM makeup")
    fun makeups(): Flow<List<Makeup>>
    @Query("SELECT * FROM makeup")
    suspend fun allMakeups(): List<Makeup>
    @Upsert suspend fun upsertMakeups(l: List<Makeup>)
    @Query("DELETE FROM makeup") suspend fun clearMakeups()

    // ---- backup ----
    @Query("SELECT * FROM topic_check") suspend fun allTopicChecks(): List<TopicCheck>
    @Query("SELECT * FROM exam_score") suspend fun allExams(): List<ExamScore>
    @Query("DELETE FROM cell_edit") suspend fun clearCellEdits()
    @Query("DELETE FROM slot_time") suspend fun clearSlotTimes()
    @Query("DELETE FROM custom_block") suspend fun clearBlocks()
    @Upsert suspend fun upsertSubjects(l: List<Subject>)
    @Upsert suspend fun upsertCategories(l: List<Category>)
    @Upsert suspend fun upsertTopics(l: List<Topic>)
    @Upsert suspend fun upsertCellEdits(l: List<CellEdit>)
    @Upsert suspend fun upsertSlotTimes(l: List<SlotTime>)
    @Upsert suspend fun upsertBlocks(l: List<CustomBlock>)
    @Upsert suspend fun upsertBlockLogs(l: List<BlockLog>)
    @Upsert suspend fun upsertTopicChecks(l: List<TopicCheck>)
    @Upsert suspend fun upsertExams(l: List<ExamScore>)

    @Query("SELECT * FROM cell_edit")
    fun cellEdits(): Flow<List<CellEdit>>

    @Query("SELECT * FROM cell_edit")
    suspend fun allCellEdits(): List<CellEdit>

    @Upsert
    suspend fun upsertCellEdit(e: CellEdit)

    @Query("DELETE FROM cell_edit WHERE periodId = :periodId AND weekday = :weekday AND slotIndex = :slot")
    suspend fun clearCellEdits(periodId: String, weekday: Int, slot: Int)

    @Query("SELECT * FROM slot_time")
    fun slotTimes(): Flow<List<SlotTime>>

    @Query("SELECT * FROM slot_time")
    suspend fun allSlotTimes(): List<SlotTime>

    @Upsert
    suspend fun upsertSlotTime(t: SlotTime)

    @Query("DELETE FROM slot_time WHERE periodId = :periodId AND slotIndex = :slot")
    suspend fun deleteSlotTime(periodId: String, slot: Int)

    @Query("SELECT * FROM custom_block ORDER BY start")
    fun customBlocks(): Flow<List<CustomBlock>>

    @Query("SELECT * FROM custom_block ORDER BY start")
    suspend fun allCustomBlocks(): List<CustomBlock>

    @Upsert
    suspend fun upsertBlock(b: CustomBlock)

    @Query("DELETE FROM custom_block WHERE id = :id")
    suspend fun deleteBlock(id: Long)

    @Query("SELECT * FROM block_log")
    fun blockLogs(): Flow<List<BlockLog>>

    @Query("SELECT * FROM block_log WHERE `key` = :key")
    suspend fun blockLog(key: String): BlockLog?

    @Query("SELECT * FROM block_log")
    suspend fun allBlockLogs(): List<BlockLog>

    @Upsert
    suspend fun upsertBlockLog(log: BlockLog)

    @Query("DELETE FROM block_log WHERE `key` = :key")
    suspend fun deleteBlockLog(key: String)

    @Query("SELECT * FROM topic_check")
    fun topicChecks(): Flow<List<TopicCheck>>

    @Query("SELECT * FROM topic_check WHERE topicId = :id")
    suspend fun topicCheck(id: String): TopicCheck?

    @Upsert
    suspend fun upsertTopicCheck(check: TopicCheck)

    @Query("SELECT * FROM exam_score ORDER BY date ASC, id ASC")
    fun examScores(): Flow<List<ExamScore>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExam(score: ExamScore)

    @Query("DELETE FROM exam_score WHERE id = :id")
    suspend fun deleteExam(id: Long)

    @Query("DELETE FROM block_log")
    suspend fun clearLogs()

    @Query("DELETE FROM topic_check")
    suspend fun clearChecks()

    @Query("DELETE FROM exam_score")
    suspend fun clearExams()
}

@Database(
    entities = [
        BlockLog::class, TopicCheck::class, ExamScore::class,
        Subject::class, Category::class, Topic::class, CellEdit::class, SlotTime::class, CustomBlock::class,
        BreakPeriod::class, Makeup::class, PeriodOverride::class, ExamTemplateRow::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class TempoDatabase : RoomDatabase() {
    abstract fun dao(): TempoDao

    companion object {
        fun create(context: Context): TempoDatabase =
            Room.databaseBuilder(context, TempoDatabase::class.java, "tempo.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()

        /** v5 → v6: exams with per-test results and exam templates. */
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `exam_score` ADD COLUMN `templateId` TEXT")
                db.execSQL("ALTER TABLE `exam_score` ADD COLUMN `title` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `exam_score` ADD COLUMN `field` TEXT")
                db.execSQL("ALTER TABLE `exam_score` ADD COLUMN `level` TEXT")
                db.execSQL("ALTER TABLE `exam_score` ADD COLUMN `results` TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS `exam_template` (`id` TEXT NOT NULL, `json` TEXT NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        /** v4 → v5: blocks can be linked to a tick-list topic. */
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cell_edit` ADD COLUMN `topicId` TEXT")
                db.execSQL("ALTER TABLE `custom_block` ADD COLUMN `topicId` TEXT")
            }
        }

        /** v3 → v4: editable periods. */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `period_override` (`id` TEXT NOT NULL, `title` TEXT, `subtitle` TEXT, `start` TEXT, `end` TEXT, `deleted` INTEGER NOT NULL, `slots` TEXT, `custom` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        /** v2 → v3: breaks, make-up decisions and one-off blocks. */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `custom_block` ADD COLUMN `date` TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS `break_period` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `start` TEXT NOT NULL, `end` TEXT NOT NULL, `mode` TEXT NOT NULL, `yearly` INTEGER NOT NULL, `note` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `makeup` (`key` TEXT NOT NULL, `state` TEXT NOT NULL, `targetDate` TEXT, `targetSlot` INTEGER, `missedCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))")
            }
        }

        /** v1 → v2: subjects/topics become first-class, editable rows. Keeps everything the user made. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `subject` (`id` TEXT NOT NULL, `name` TEXT, `color` INTEGER NOT NULL, `position` INTEGER NOT NULL, `note` TEXT, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `category` (`id` TEXT NOT NULL, `subject` TEXT NOT NULL, `title` TEXT NOT NULL, `questions` INTEGER, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `topic` (`id` TEXT NOT NULL, `subject` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `name` TEXT NOT NULL, `details` TEXT NOT NULL, `duration` TEXT NOT NULL, `timeframe` TEXT NOT NULL, `extraLabel` TEXT, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("INSERT OR IGNORE INTO `subject` (id, name, color, position, note) SELECT id, name, color, position + 100, NULL FROM `custom_subject`")
                db.execSQL("INSERT OR IGNORE INTO `category` (id, subject, title, questions, position) SELECT id || '.main', id, '', NULL, 0 FROM `custom_subject`")
                db.execSQL(
                    "INSERT OR IGNORE INTO `topic` (id, subject, categoryId, name, details, duration, timeframe, extraLabel, position) " +
                        "SELECT 'custom.' || id, subject, " +
                        "CASE WHEN groupId <> '' THEN subject || '.' || groupId WHEN subject = 'kpss' THEN 'kpss.turkish' " +
                        "WHEN subject LIKE 'c:%' THEN subject || '.main' ELSE subject || '.all' END, " +
                        "name, sub, '', '', NULL, 1000 + id FROM `custom_topic`",
                )
                db.execSQL("DROP TABLE IF EXISTS `custom_subject`")
                db.execSQL("DROP TABLE IF EXISTS `custom_topic`")
            }
        }
    }
}
