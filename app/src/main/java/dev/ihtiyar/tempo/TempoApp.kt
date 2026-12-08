package dev.ihtiyar.tempo

import android.app.Application
import android.content.Context
import dev.ihtiyar.tempo.alarm.AlarmScheduler
import dev.ihtiyar.tempo.alarm.Notifications
import dev.ihtiyar.tempo.data.db.TempoDatabase
import dev.ihtiyar.tempo.data.plan.CustomData
import dev.ihtiyar.tempo.data.plan.PlanEngine
import dev.ihtiyar.tempo.data.plan.Schedule
import dev.ihtiyar.tempo.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Tiny manual DI container. */
class TempoApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val plan: PlanEngine by lazy { PlanEngine.load(this) }
    val db: TempoDatabase by lazy { TempoDatabase.create(this) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val scheduler: AlarmScheduler by lazy { AlarmScheduler(this) }

    /** Live stream of the user's customizations. */
    val customData: Flow<CustomData> by lazy {
        val dao = db.dao()
        val content = combine(dao.subjects(), dao.categories(), dao.topics()) { s, c, t -> Triple(s, c, t) }
        val overlay = combine(dao.cellEdits(), dao.slotTimes(), dao.customBlocks()) { e, st, b -> Triple(e, st, b) }
        combine(content, overlay, dao.breaks(), dao.makeups(), dao.periodOverrides()) { (s, c, t), (e, st, b), br, mk, po ->
            CustomData(s, c, t, e, st, b, br, mk, po)
        }
    }

    /** One-shot effective schedule (for receivers, services and the scheduler). */
    suspend fun schedule(): Schedule {
        ensureSeeded()
        val dao = db.dao()
        val custom = CustomData(
            dao.allSubjects(), dao.allCategories(), dao.allTopics(),
            dao.allCellEdits(), dao.allSlotTimes(), dao.allCustomBlocks(),
            dao.allBreaks(), dao.allMakeups(), dao.allPeriodOverrides(),
        )
        val st = settings.current()
        return Schedule(plan, custom, st.usePresetPlan, st.planOffsetDays)
    }

    /** Display name of a subject id: the user's name if set, else the built-in localized name. */
    fun subjectName(ctx: Context, id: String): String {
        val custom = runBlocking { db.dao().allSubjects() }.firstOrNull { it.id == id }?.name
        return custom?.takeIf { it.isNotBlank() } ?: if (id.startsWith("c:")) id else ctx.getString(Notifications.subjectRes(id))
    }

    private val seedLock = kotlinx.coroutines.sync.Mutex()

    /** Copies the built-in subjects/topics into the database once (see [PresetSeeder]). */
    suspend fun ensureSeeded(force: Boolean = false) = seedLock.withLock {
        val prefs = getSharedPreferences("seed", MODE_PRIVATE)
        val from = prefs.getInt("version", 0)
        if (from == 0 && !force && !getSharedPreferences("seed", MODE_PRIVATE).contains("first_use_prev")) {
            // Fresh install (no earlier seeding): ask "sample plan or empty?" on first launch.
            if (db.dao().allBlockLogs().isEmpty()) settings.setOnboardingNeeded(true)
        }
        if (force || from < SEED_VERSION) {
            dev.ihtiyar.tempo.data.plan.PresetSeeder.seed(db.dao(), plan)
            // v2: the old "longBreak mode" becomes a regular break entry.
            if ((force || from < 2) && db.dao().allBreaks().none { it.name == "Uzun ara" }) {
                val st = settings.current()
                db.dao().upsertBreak(
                    dev.ihtiyar.tempo.data.db.BreakPeriod(
                        name = "Uzun ara",
                        start = st.longBreakStart ?: plan.plan.longBreak.start,
                        end = st.longBreakEnd ?: plan.plan.longBreak.end,
                        mode = "SKIP",
                    ),
                )
            }
            // v3: the plan has four subjects and starts a week later; drop the subjects it no longer has.
            if (from in 1..2) {
                listOf("physics", "engineering", "blender").forEach { id ->
                    db.dao().deleteTopicsOf(id)
                    db.dao().deleteCategoriesOf(id)
                    db.dao().deleteBlocksOf(id)
                    db.dao().deleteSubject(id)
                }
            }
            prefs.edit().putInt("version", SEED_VERSION).apply()
        }
    }

    /** First day the app was used: blocks before this never count as missed. */
    val firstUse: java.time.LocalDate by lazy {
        val p = getSharedPreferences("seed", MODE_PRIVATE)
        p.getString("first_use", null)?.let(java.time.LocalDate::parse) ?: java.time.LocalDate.now().also {
            p.edit().putString("first_use", it.toString()).apply()
        }
    }

    fun makeupSince(today: java.time.LocalDate) = maxOf(firstUse, today.minusDays(180))

    suspend fun makeupData(now: java.time.LocalDateTime = java.time.LocalDateTime.now()): dev.ihtiyar.tempo.data.plan.MakeupData {
        val sch = schedule()
        val logs = db.dao().allBlockLogs().associateBy { it.key }
        return dev.ihtiyar.tempo.data.plan.Makeups.compute(sch, logs, now, makeupSince(now.toLocalDate()))
    }

    /** Puts pending topics (all, or [keys]) into the next block of the same subject, max one per block. */
    suspend fun planPendingToNext(keys: Collection<String>? = null): Int {
        val now = java.time.LocalDateTime.now()
        val sch = schedule()
        val data = makeupData(now)
        val taken = data.planned.mapNotNull { it.targetKey }.toMutableSet()
        val out = mutableListOf<dev.ihtiyar.tempo.data.db.Makeup>()
        for (item in data.pending.filter { keys == null || it.key in keys }) {
            val from = maxOf(now, item.source.endAt)
            val slot = dev.ihtiyar.tempo.data.plan.Makeups.nextSlotFor(sch, item.source.subject, from, taken) ?: continue
            taken += slot.key
            out += dev.ihtiyar.tempo.data.db.Makeup(item.key, "PLANNED", slot.date.toString(), slot.slotIndex, item.missedCount)
        }
        db.dao().upsertMakeups(out)
        return out.size
    }

    override fun onCreate() {
        super.onCreate()
        firstUse
        Notifications.createChannels(this)
        appScope.launch { ensureSeeded() }
    }

    companion object {
        const val SEED_VERSION = 3
    }
}

val Context.tempo: TempoApp get() = applicationContext as TempoApp
