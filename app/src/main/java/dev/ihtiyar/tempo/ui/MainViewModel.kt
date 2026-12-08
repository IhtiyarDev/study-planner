package dev.ihtiyar.tempo.ui

import android.app.Application
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ihtiyar.tempo.alarm.AlarmActions
import dev.ihtiyar.tempo.alarm.AlarmEvent
import dev.ihtiyar.tempo.alarm.AlarmPlanner
import dev.ihtiyar.tempo.alarm.Notifications
import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.db.ExamScore
import dev.ihtiyar.tempo.data.db.TopicCheck
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.data.db.CellEdit
import dev.ihtiyar.tempo.data.db.CustomBlock
import dev.ihtiyar.tempo.data.db.Category
import dev.ihtiyar.tempo.data.db.Subject
import dev.ihtiyar.tempo.data.db.Topic
import dev.ihtiyar.tempo.data.db.SlotTime
import dev.ihtiyar.tempo.data.plan.PlanEngine
import dev.ihtiyar.tempo.data.plan.Schedule
import dev.ihtiyar.tempo.data.settings.AppSettings
import dev.ihtiyar.tempo.data.settings.ThemeMode
import dev.ihtiyar.tempo.tempo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class PermissionState(
    val notifications: Boolean = true,
    val exactAlarms: Boolean = true,
    val fullScreen: Boolean = true,
    val batteryUnrestricted: Boolean = true,
) {
    val allGood get() = notifications && exactAlarms && fullScreen
}

/** Everything the screens need, as plain immutable data (also used by screenshot tests). */
data class AppState(
    val schedule: Schedule,
    val now: LocalDateTime,
    val settings: AppSettings = AppSettings(),
    val logs: Map<String, BlockLog> = emptyMap(),
    val checks: Map<String, TopicCheck> = emptyMap(),
    val exams: List<ExamScore> = emptyList(),
    val upcoming: List<AlarmEvent> = emptyList(),
    val breakStartedAt: LocalDateTime? = null,
    val permissions: PermissionState = PermissionState(),
    val makeups: dev.ihtiyar.tempo.data.plan.MakeupData = dev.ihtiyar.tempo.data.plan.MakeupData(),
    /** Finished blocks linked to a topic that still need "done / not finished". */
    val topicPrompts: List<Block> = emptyList(),
    val examTemplates: List<dev.ihtiyar.tempo.data.exam.ExamTemplate> = dev.ihtiyar.tempo.data.exam.ExamPresets.all,
) {
    /** n/N progress of a topic's planned days (null if it isn't linked to dated blocks). */
    fun topicProgress(topicId: String): Pair<Int, Int>? {
        val occ = schedule.topicOccurrences[topicId] ?: return null
        return occ.count { status(it) == BlockStatus.DONE } to occ.size
    }
    val engine: PlanEngine get() = schedule.engine
    val today: LocalDate get() = now.toLocalDate()
    fun status(b: Block): BlockStatus? = logs[b.key]?.status
}

/** All user intents. Implemented by [MainViewModel]; screenshot tests use a no-op. */
interface AppActions {
    fun markBlock(block: Block, status: BlockStatus?) {}
    fun toggleTopic(id: String) {}
    fun toggleTopicExtra(id: String) {}
    fun addExam(date: LocalDate, net: Double, note: String) {}
    fun deleteExam(id: Long) {}
    fun toggleBreak() {}
    fun setTheme(mode: ThemeMode) {}
    fun setAlarmsEnabled(on: Boolean) {}
    fun setSubjectMuted(subject: String, muted: Boolean) {}
    fun setEndAlarm(on: Boolean) {}
    fun setSundayQuiet(on: Boolean) {}
    fun setLongBreakMode(on: Boolean) {}
    fun setLongBreakRange(start: LocalDate, end: LocalDate) {}
    fun setVibrate(on: Boolean) {}
    fun setRingMinutes(m: Int) {}
    fun testAlarm() {}
    fun resetProgress() {}
    fun clockExported(periodId: String?, keys: Set<String> = emptySet()) {}
    fun setUsePreset(on: Boolean) {}
    fun setSoundRamp(on: Boolean) {}
    fun setAlarmSound(uri: String?, name: String?) {}
    /** [name] null keeps the built-in localized name. */
    fun saveSubject(id: String?, name: String?, color: Long) {}
    fun deleteSubject(id: String) {}
    fun saveCategory(id: String?, subject: String, title: String, questions: Int?) {}
    fun deleteCategory(id: String) {}
    fun saveTopic(topic: Topic) {}
    fun deleteTopic(id: String) {}
    fun saveExam(score: ExamScore) {}
    fun saveExamTemplate(t: dev.ihtiyar.tempo.data.exam.ExamTemplate) {}
    fun deleteExamTemplate(id: String) {}
    fun resetExamTemplate(id: String) {}
    fun setSnoozeMinutes(m: Int) {}
    fun restoreBuiltIns() {}
    fun clearAllContent() {}

    // ---- notifications ----
    fun setPreAlerts(v: Set<Int>) {}
    fun setSubjectAlerts(subject: String, v: Set<Int>?) {}
    fun setNotificationsEnabled(on: Boolean) {}
    fun setSubjectNotifyMuted(subject: String, muted: Boolean) {}

    // ---- alarms ----
    fun setAlarmLeads(v: Set<Int>) {}
    fun setEndRing(on: Boolean) {}
    /** null [leads] / [endRing] follow the general alarm setting. */
    fun setSubjectAlarm(subject: String, enabled: Boolean, leads: Set<Int>?, endRing: Boolean?) {}
    /** null [uri] goes back to the general alarm sound. */
    fun setSubjectSound(subject: String, uri: String?, name: String?) {}
    fun setEveningSummary(on: Boolean, time: String? = null) {}
    fun setBreakReminder(on: Boolean) {}
    fun setMakeupDay(on: Boolean, day: Int, start: String, end: String) {}

    // ---- breaks & make-up ----
    /** [then]: null = leave topics in the list, "NEXT" = plan into next blocks, "SKIP" = skip them all. */
    fun saveBreak(b: dev.ihtiyar.tempo.data.db.BreakPeriod, then: String? = null) {}
    fun deleteBreak(id: Long) {}
    fun setMakeupState(keys: Collection<String>, state: String) {}
    fun planMakeupsNext(keys: Collection<String>) {}
    fun planMakeupsAt(keys: Collection<String>, date: LocalDate, slot: Int) {}
    fun planMakeupsNewBlock(keys: Collection<String>, date: LocalDate, subject: String, start: String, end: String) {}
    fun planMakeupsOnMakeupDay(keys: Collection<String>) {}

    // ---- plan setup ----
    /** Sample plan starting on [start] (from [periodId], or the first period). */
    fun startSamplePlan(start: LocalDate, periodId: String?) {}
    fun startEmpty() {}
    fun moveSamplePlan(newStart: LocalDate) {}
    fun clearProgram() {}
    fun savePeriod(id: String?, title: String, subtitle: String, start: LocalDate, end: LocalDate, slots: List<dev.ihtiyar.tempo.data.plan.Slot>, shiftFollowing: Boolean) {}
    fun deletePeriod(id: String) {}
    fun restoreProgram() {}
    /** [week] = -1 → every week of the period. */
    fun editCell(periodId: String, weekday: Int, slot: Int, week: Int, topic: String?, subject: String?, hidden: Boolean = false, topicId: String? = null) {}
    /** "I finished today's part" for a topic-linked block; ticks the topic after its last day. */
    fun completeTopicDay(block: Block) {}
    fun resetCell(periodId: String, weekday: Int, slot: Int) {}
    fun setSlotTime(periodId: String, slot: Int, start: String?, end: String?) {}
    fun saveBlock(block: CustomBlock) {}
    fun deleteBlock(id: Long) {}
}

object NoActions : AppActions

@OptIn(FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app), AppActions {
    private val t = app.tempo
    private val dao = t.db.dao()
    private val breakAt = MutableStateFlow<LocalDateTime?>(null)
    private val perms = MutableStateFlow(PermissionState())

    private val ticker = flow {
        while (true) {
            emit(LocalDateTime.now().withNano(0))
            delay(15_000)
        }
    }

    private val data = combine(t.settings.settings, dao.blockLogs(), dao.topicChecks(), dao.examScores(), dao.examTemplates()) { s, l, c, e, tp ->
        Quad(s, l.associateBy { it.key }, c.associateBy { it.topicId }, e, tp)
    }

    private val schedule = combine(t.customData, t.settings.settings) { c, s -> Schedule(t.plan, c, s.usePresetPlan, s.planOffsetDays) }

    val state: StateFlow<AppState?> = combine(ticker, data, breakAt, perms, schedule) { now, d, br, p, sch ->
        val mk = dev.ihtiyar.tempo.data.plan.Makeups.compute(sch, d.b, now, t.makeupSince(now.toLocalDate()))
        val prompts = (14L downTo 0L).flatMap { sch.blocksOn(now.toLocalDate().minusDays(it)) }.filter { b ->
            val tid = b.topicId
            val st = d.b[b.key]?.status
            tid != null && now.isAfter(b.endAt) && (st == null || st == BlockStatus.STARTED) &&
                d.c[tid]?.done != true && sch.topic(tid) != null && !b.date.isBefore(t.firstUse)
        }
        AppState(
            makeups = mk,
            topicPrompts = prompts,
            schedule = sch,
            now = now,
            settings = d.a,
            logs = d.b,
            checks = d.c,
            exams = d.d,
            examTemplates = effectiveTemplates(d.e),
            upcoming = AlarmPlanner.upcoming(sch, d.a, d.b, emptyList(), now, limit = 16, horizonDays = 30),
            breakStartedAt = br,
            permissions = p,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Keep AlarmManager in sync with settings and progress.
        viewModelScope.launch {
            combine(t.settings.settings, dao.blockLogs(), t.customData) { s, l, c -> Triple(s, l.size, c) }
                .drop(1)
                .debounce(600)
                .collect { t.scheduler.rescheduleAll() }
        }
        viewModelScope.launch { t.scheduler.rescheduleAll() }
        refreshPermissions()
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        val pm = ctx.getSystemService(PowerManager::class.java)
        perms.value = PermissionState(
            notifications = Notifications.canPost(ctx),
            exactAlarms = t.scheduler.canScheduleExact(),
            fullScreen = Notifications.canFullScreen(ctx),
            batteryUnrestricted = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        )
        viewModelScope.launch { t.scheduler.rescheduleAll() }
    }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    override fun markBlock(block: Block, status: BlockStatus?) = io {
        AlarmActions.mark(getApplication(), block.date, block.slotIndex, block.subject, status)
        if (status == BlockStatus.DONE) breakAt.value = null
    }

    override fun toggleTopic(id: String) = io {
        val old = dao.topicCheck(id)
        dao.upsertTopicCheck((old ?: TopicCheck(id, false)).copy(done = !(old?.done ?: false), updatedAt = System.currentTimeMillis()))
    }

    override fun toggleTopicExtra(id: String) = io {
        val old = dao.topicCheck(id)
        dao.upsertTopicCheck((old ?: TopicCheck(id, false)).copy(extraDone = !(old?.extraDone ?: false), updatedAt = System.currentTimeMillis()))
    }

    override fun addExam(date: LocalDate, net: Double, note: String) = io { dao.insertExam(ExamScore(date = date.toString(), net = net, note = note)) }
    override fun deleteExam(id: Long) = io { dao.deleteExam(id) }

    override fun toggleBreak() {
        breakAt.value = if (breakAt.value == null) LocalDateTime.now() else null
    }

    override fun setTheme(mode: ThemeMode) = io { t.settings.setTheme(mode) }
    override fun setAlarmsEnabled(on: Boolean) = io { t.settings.setAlarmsEnabled(on) }
    override fun setSubjectMuted(subject: String, muted: Boolean) = io { t.settings.setSubjectMuted(subject, muted) }
    override fun setNotificationsEnabled(on: Boolean) = io { t.settings.setNotificationsEnabled(on) }
    override fun setSubjectNotifyMuted(subject: String, muted: Boolean) = io { t.settings.setSubjectNotifyMuted(subject, muted) }
    override fun setAlarmLeads(v: Set<Int>) = io { t.settings.setAlarmLeads(v) }
    override fun setEndRing(on: Boolean) = io { t.settings.setEndRing(on) }
    override fun setSubjectAlarm(subject: String, enabled: Boolean, leads: Set<Int>?, endRing: Boolean?) = io {
        t.settings.setSubjectAlarm(subject, !enabled, leads, endRing)
    }
    override fun setSubjectSound(subject: String, uri: String?, name: String?) = io { t.settings.setSubjectSound(subject, uri, name) }
    override fun setEndAlarm(on: Boolean) = io { t.settings.setEndAlarm(on) }
    override fun setSundayQuiet(on: Boolean) = io { t.settings.setSundayQuiet(on) }
    override fun setLongBreakMode(on: Boolean) = io { t.settings.setLongBreakMode(on) }
    override fun setLongBreakRange(start: LocalDate, end: LocalDate) = io {
        t.settings.setLongBreakRange(minOf(start, end).toString(), maxOf(start, end).toString())
    }
    override fun setVibrate(on: Boolean) = io { t.settings.setVibrate(on) }
    override fun setRingMinutes(m: Int) = io { t.settings.setRingMinutes(m) }
    override fun clockExported(periodId: String?, keys: Set<String>) = io { t.settings.setClockExported(periodId, keys) }
    override fun setUsePreset(on: Boolean) = io { t.settings.setUsePreset(on) }
    override fun setSoundRamp(on: Boolean) = io { t.settings.setSoundRamp(on) }
    override fun setAlarmSound(uri: String?, name: String?) = io { t.settings.setAlarmSound(uri, name) }

    override fun saveSubject(id: String?, name: String?, color: Long) = io {
        val existing = dao.allSubjects()
        val old = existing.firstOrNull { it.id == id }
        val sid = id ?: "c:${System.currentTimeMillis().toString(36)}"
        dao.upsertSubject(
            Subject(
                id = sid,
                name = name?.trim()?.takeIf { it.isNotEmpty() },
                color = color,
                position = old?.position ?: ((existing.maxOfOrNull { it.position } ?: 0) + 1),
                note = old?.note,
            ),
        )
        if (old == null) dao.upsertCategory(Category("$sid.main", sid, "", null, 0))
    }

    override fun deleteSubject(id: String) = io {
        dao.deleteTopicsOf(id)
        dao.deleteCategoriesOf(id)
        dao.deleteBlocksOf(id)
        dao.deleteSubject(id)
    }

    override fun saveCategory(id: String?, subject: String, title: String, questions: Int?) = io {
        val cats = dao.allCategories().filter { it.subject == subject }
        val old = cats.firstOrNull { it.id == id }
        dao.upsertCategory(
            Category(
                id = id ?: "$subject.${System.currentTimeMillis().toString(36)}",
                subject = subject,
                title = title.trim(),
                questions = questions,
                position = old?.position ?: ((cats.maxOfOrNull { it.position } ?: -1) + 1),
            ),
        )
    }

    override fun deleteCategory(id: String) = io {
        dao.deleteTopicsOfCategory(id)
        dao.deleteCategory(id)
    }

    override fun saveTopic(topic: Topic) = io {
        val t = if (topic.id.isEmpty()) {
            val inCat = dao.allTopics().filter { it.categoryId == topic.categoryId }
            topic.copy(id = "u.${System.currentTimeMillis().toString(36)}", position = (inCat.maxOfOrNull { it.position } ?: -1) + 1)
        } else topic
        dao.upsertTopic(t.copy(name = t.name.trim(), details = t.details.trim(), duration = t.duration.trim(), timeframe = t.timeframe.trim()))
    }

    override fun deleteTopic(id: String) = io { dao.deleteTopic(id) }
    override fun saveExam(score: ExamScore) = io { dao.upsertExam(score) }
    override fun saveExamTemplate(t: dev.ihtiyar.tempo.data.exam.ExamTemplate) = io {
        val id = t.id.ifBlank { "x:${System.currentTimeMillis().toString(36)}" }
        dao.upsertExamTemplate(dev.ihtiyar.tempo.data.db.ExamTemplateRow(id, dev.ihtiyar.tempo.data.exam.encodeTemplate(t.copy(id = id))))
    }
    override fun deleteExamTemplate(id: String) = io {
        if (dev.ihtiyar.tempo.data.exam.ExamPresets.byId(id) != null) {
            dao.upsertExamTemplate(dev.ihtiyar.tempo.data.db.ExamTemplateRow(id, "{}", deleted = true))
        } else dao.deleteExamTemplate(id)
    }
    override fun resetExamTemplate(id: String) = io { dao.deleteExamTemplate(id) }
    override fun setSnoozeMinutes(m: Int) = io { t.settings.setSnoozeMinutes(m) }
    override fun restoreBuiltIns() = io { t.ensureSeeded(force = true) }

    override fun setPreAlerts(v: Set<Int>) = io { t.settings.setPreAlerts(v) }
    override fun setSubjectAlerts(subject: String, v: Set<Int>?) = io { t.settings.setSubjectAlerts(subject, v) }
    override fun setEveningSummary(on: Boolean, time: String?) = io { t.settings.setEveningSummary(on, time) }
    override fun setBreakReminder(on: Boolean) = io { t.settings.setBreakReminder(on) }
    override fun setMakeupDay(on: Boolean, day: Int, start: String, end: String) = io { t.settings.setMakeupDay(on, day, start, end) }

    override fun saveBreak(b: dev.ihtiyar.tempo.data.db.BreakPeriod, then: String?) = io {
        // A second save of a just-created break (decision sheet) must update, not duplicate it.
        val id = if (b.id != 0L) b.id else dao.allBreaks().firstOrNull { it.name == b.name && it.start == b.start && it.end == b.end }?.id ?: 0L
        dao.upsertBreak(b.copy(id = id))
        if (then == null || b.mode != "MAKEUP") return@io
        val st = LocalDate.parse(b.start)
        val en = LocalDate.parse(b.end)
        val keys = t.makeupData().pending
            .filter { it.reason == dev.ihtiyar.tempo.data.plan.MakeupReason.BREAK && !it.source.date.isBefore(st) && !it.source.date.isAfter(en) }
            .map { it.key }
        when (then) {
            "NEXT" -> t.planPendingToNext(keys)
            "SKIP" -> dao.upsertMakeups(keys.map { dev.ihtiyar.tempo.data.db.Makeup(it, "SKIPPED") })
        }
    }

    override fun deleteBreak(id: Long) = io { dao.deleteBreak(id) }

    private suspend fun applyOffset(newOffset: Long) {
        val old = t.settings.current().planOffsetDays
        val delta = newOffset - old
        t.settings.setPlanOffset(newOffset)
        // The sample "Uzun ara" break moves together with the plan.
        dao.allBreaks().filter { it.name == "Uzun ara" && !it.yearly }.forEach {
            dao.upsertBreak(it.copy(start = LocalDate.parse(it.start).plusDays(delta).toString(), end = LocalDate.parse(it.end).plusDays(delta).toString()))
        }
    }

    override fun startSamplePlan(start: LocalDate, periodId: String?) = io {
        val anchor = periodId?.let { id -> t.plan.plan.periods.firstOrNull { it.id == id }?.let { LocalDate.parse(it.start) } } ?: t.plan.planStart
        applyOffset(java.time.temporal.ChronoUnit.DAYS.between(anchor, start))
        t.settings.setUsePreset(true)
        t.settings.setOnboardingNeeded(false)
    }

    override fun startEmpty() = io {
        dao.clearTopics(); dao.clearCategories(); dao.clearSubjects(); dao.clearBreaks()
        t.settings.setUsePreset(false)
        t.settings.setOnboardingNeeded(false)
    }

    override fun moveSamplePlan(newStart: LocalDate) = io {
        applyOffset(java.time.temporal.ChronoUnit.DAYS.between(t.plan.planStart, newStart))
    }

    override fun clearProgram() = io {
        dao.clearCellEdits(); dao.clearSlotTimes(); dao.clearBlocks(); dao.clearPeriodOverrides()
        t.settings.setUsePreset(false)
    }

    override fun restoreProgram() = io { t.settings.setUsePreset(true) }

    override fun savePeriod(
        id: String?, title: String, subtitle: String, start: LocalDate, end: LocalDate,
        slots: List<dev.ihtiyar.tempo.data.plan.Slot>, shiftFollowing: Boolean,
    ) = io {
        val sch = t.schedule()
        val old = dao.allPeriodOverrides().associateBy { it.id }
        val out = mutableListOf<dev.ihtiyar.tempo.data.db.PeriodOverride>()
        val effOld = id?.let { sch.effById(it) }
        if (effOld != null && shiftFollowing) {
            val delta = java.time.temporal.ChronoUnit.DAYS.between(effOld.start, start)
            if (delta != 0L) sch.periods.filter { it.start.isAfter(effOld.start) && it.period.id != id }.forEach { p ->
                val o = old[p.period.id] ?: dev.ihtiyar.tempo.data.db.PeriodOverride(p.period.id, custom = p.custom)
                out += o.copy(start = p.start.plusDays(delta).toString(), end = p.end.plusDays(delta).toString())
            }
        }
        val pid = id ?: "u:${System.currentTimeMillis().toString(36)}"
        val base = old[pid] ?: dev.ihtiyar.tempo.data.db.PeriodOverride(pid, custom = id == null || effOld?.custom == true)
        out += base.copy(
            title = title.trim().ifBlank { null },
            subtitle = subtitle.trim(),
            start = start.toString(),
            end = end.toString(),
            slots = dev.ihtiyar.tempo.data.plan.encodeSlots(slots),
            deleted = false,
        )
        dao.upsertPeriodOverrides(out)
        if (id == null) t.settings.setUsePreset(t.settings.current().usePresetPlan)
    }

    override fun deletePeriod(id: String) = io {
        val old = dao.allPeriodOverrides().firstOrNull { it.id == id }
        val isCustom = old?.custom ?: id.startsWith("u:")
        dao.upsertPeriodOverrides(listOf((old ?: dev.ihtiyar.tempo.data.db.PeriodOverride(id, custom = isCustom)).copy(deleted = true)))
    }

    override fun setMakeupState(keys: Collection<String>, state: String) = io {
        val old = dao.allMakeups().associateBy { it.key }
        dao.upsertMakeups(keys.map { k -> dev.ihtiyar.tempo.data.db.Makeup(k, state, missedCount = old[k]?.missedCount ?: 0) })
    }

    override fun planMakeupsNext(keys: Collection<String>) = io { t.planPendingToNext(keys) }

    override fun planMakeupsAt(keys: Collection<String>, date: LocalDate, slot: Int) = io {
        val old = dao.allMakeups().associateBy { it.key }
        dao.upsertMakeups(keys.map { k -> dev.ihtiyar.tempo.data.db.Makeup(k, "PLANNED", date.toString(), slot, old[k]?.missedCount ?: 0) })
    }

    override fun planMakeupsNewBlock(keys: Collection<String>, date: LocalDate, subject: String, start: String, end: String) = io {
        dao.upsertBlock(CustomBlock(subject = subject, topic = getApplication<Application>().getString(dev.ihtiyar.tempo.R.string.makeup_session), days = 0, start = start, end = end, date = date.toString()))
        val created = dao.allCustomBlocks().filter { it.date == date.toString() && it.start == start }.maxByOrNull { it.id } ?: return@io
        val old = dao.allMakeups().associateBy { it.key }
        dao.upsertMakeups(keys.map { k -> dev.ihtiyar.tempo.data.db.Makeup(k, "PLANNED", date.toString(), dev.ihtiyar.tempo.data.plan.CUSTOM_SLOT_BASE + created.id.toInt(), old[k]?.missedCount ?: 0) })
    }

    override fun planMakeupsOnMakeupDay(keys: Collection<String>) = io {
        val st = t.settings.current()
        var d = LocalDate.now().plusDays(1)
        val sch = t.schedule()
        while (d.dayOfWeek.value != st.makeupDay || sch.breakOn(d) != null) d = d.plusDays(1)
        val existing = dao.allCustomBlocks().firstOrNull { it.date == d.toString() && it.start == st.makeupStart }
        val block = existing ?: run {
            dao.upsertBlock(CustomBlock(subject = "review", topic = getApplication<Application>().getString(dev.ihtiyar.tempo.R.string.makeup_session), days = 0, start = st.makeupStart, end = st.makeupEnd, date = d.toString()))
            dao.allCustomBlocks().filter { it.date == d.toString() && it.start == st.makeupStart }.maxByOrNull { it.id }
        } ?: return@io
        val old = dao.allMakeups().associateBy { it.key }
        dao.upsertMakeups(keys.map { k -> dev.ihtiyar.tempo.data.db.Makeup(k, "PLANNED", d.toString(), dev.ihtiyar.tempo.data.plan.CUSTOM_SLOT_BASE + block.id.toInt(), old[k]?.missedCount ?: 0) })
    }
    override fun clearAllContent() = io {
        dao.clearTopics()
        dao.clearCategories()
        dao.clearSubjects()
    }

    override fun editCell(periodId: String, weekday: Int, slot: Int, week: Int, topic: String?, subject: String?, hidden: Boolean, topicId: String?) = io {
        if (week == -1) dao.clearCellEdits(periodId, weekday, slot)
        dao.upsertCellEdit(CellEdit(periodId, weekday, slot, week, topic?.trim(), subject, hidden, topicId))
    }

    override fun completeTopicDay(block: Block) = io {
        AlarmActions.mark(getApplication(), block.date, block.slotIndex, block.subject, BlockStatus.DONE)
        val tid = block.topicId ?: return@io
        val sch = t.schedule()
        val logs = dao.allBlockLogs().associateBy { it.key }
        val occ = sch.topicOccurrences[tid]
        val allDone = occ == null || occ.all { it.key == block.key || logs[it.key]?.status == BlockStatus.DONE }
        if (allDone) dao.upsertTopicCheck(TopicCheck(tid, true))
    }

    override fun resetCell(periodId: String, weekday: Int, slot: Int) = io { dao.clearCellEdits(periodId, weekday, slot) }

    override fun setSlotTime(periodId: String, slot: Int, start: String?, end: String?) = io {
        if (start == null || end == null) dao.deleteSlotTime(periodId, slot) else dao.upsertSlotTime(SlotTime(periodId, slot, start, end))
    }

    override fun saveBlock(block: CustomBlock) = io { dao.upsertBlock(block) }
    override fun deleteBlock(id: Long) = io { dao.deleteBlock(id) }

    override fun testAlarm() {
        val s = state.value
        val b = s?.schedule?.blocksOn(s.today)?.firstOrNull() ?: s?.schedule?.blocksOn(s.schedule.startDate)?.firstOrNull()
        t.scheduler.scheduleTest(b?.subject ?: "kpss", b?.topic ?: "Test")
    }

    override fun resetProgress() = io {
        dao.clearLogs()
        dao.clearChecks()
        dao.clearExams()
    }
}

private data class Quad<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

/** Built-in templates (with the user's edits) followed by the user's own, minus deleted ones. */
fun effectiveTemplates(rows: List<dev.ihtiyar.tempo.data.db.ExamTemplateRow>): List<dev.ihtiyar.tempo.data.exam.ExamTemplate> {
    val byId = rows.associateBy { it.id }
    val builtIn = dev.ihtiyar.tempo.data.exam.ExamPresets.all.mapNotNull { p ->
        val row = byId[p.id]
        when {
            row?.deleted == true -> null
            row != null -> dev.ihtiyar.tempo.data.exam.decodeTemplate(row.json)?.copy(builtIn = true) ?: p
            else -> p
        }
    }
    val own = rows.filter { !it.deleted && dev.ihtiyar.tempo.data.exam.ExamPresets.byId(it.id) == null }
        .mapNotNull { dev.ihtiyar.tempo.data.exam.decodeTemplate(it.json) }
    return builtIn + own
}
