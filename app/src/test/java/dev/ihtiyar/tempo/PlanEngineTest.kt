package dev.ihtiyar.tempo

import dev.ihtiyar.tempo.alarm.AlarmPlanner
import dev.ihtiyar.tempo.alarm.AlarmType
import dev.ihtiyar.tempo.alarm.ClockExporter
import dev.ihtiyar.tempo.alarm.ClockKind
import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.db.CellEdit
import dev.ihtiyar.tempo.data.db.CustomBlock
import dev.ihtiyar.tempo.data.db.SlotTime
import dev.ihtiyar.tempo.data.plan.Makeups
import dev.ihtiyar.tempo.data.plan.PlanEngine
import dev.ihtiyar.tempo.data.plan.Schedule
import dev.ihtiyar.tempo.data.plan.dayBit
import dev.ihtiyar.tempo.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class PlanEngineTest {
    private val engine = PlanEngine.parse(File("src/main/assets/plan.json").readText())
    private val preset = dev.ihtiyar.tempo.data.plan.PresetSeeder.content(engine)
    private val schedule = Schedule(engine, preset)

    /** First Monday of the plan (it starts on Tuesday 8 Dec 2026). */
    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun `plan starts on a Tuesday and has four subjects a day`() {
        assertEquals(LocalDate.of(2026, 12, 8), engine.planStart)
        assertEquals(DayOfWeek.TUESDAY, engine.planStart.dayOfWeek)
        assertEquals(LocalDate.of(2029, 2, 7), engine.planEnd)
        assertEquals(13, engine.plan.periods.size)
        assertEquals(listOf("kpss", "english", "modeling", "project"), engine.blocksOn(engine.planStart).map { it.subject })
        assertEquals("Sözcükte anlam", engine.blocksOn(engine.planStart).first().topic)
    }

    @Test
    fun `first monday matches the design`() {
        val blocks = engine.blocksOn(monday)
        assertEquals(4, blocks.size)
        assertEquals("Temel kavramlar", blocks[0].topic)
        assertEquals("kpss", blocks[0].subject)
        assertEquals(150, blocks[0].minutes)
        assertEquals("To be", blocks[1].topic)
        assertEquals("project", blocks[3].subject)
    }

    @Test
    fun `month long periods count weeks from their first day`() {
        val dec = engine.periodFor(LocalDate.of(2026, 12, 8))!!
        assertEquals(0, engine.weekIndex(dec, monday))
        assertEquals(1, engine.weekIndex(dec, LocalDate.of(2026, 12, 15)))
        assertEquals(3, engine.weekIndex(dec, LocalDate.of(2027, 1, 7)))
        assertEquals(schedule.weekOf(dec, LocalDate.of(2026, 12, 29)), engine.weekIndex(dec, LocalDate.of(2026, 12, 29)))
    }

    @Test
    fun `multi month periods are split into four equal blocks`() {
        val p = engine.periodFor(LocalDate.of(2028, 2, 8))!!
        assertEquals(0, engine.weekIndex(p, LocalDate.of(2028, 2, 8)))
        assertEquals(3, engine.weekIndex(p, LocalDate.of(2028, 5, 7)))
        assertEquals(2, engine.weekIndex(p, LocalDate.of(2028, 4, 1)))
    }

    @Test
    fun `sunday has free slots and longBreak gap has no blocks`() {
        val sunday = engine.blocksOn(LocalDate.of(2026, 12, 13))
        assertEquals(2, sunday.size)
        assertTrue(engine.blocksOn(LocalDate.of(2027, 7, 8)).isEmpty())
        assertTrue(engine.isLongBreakGap(LocalDate.of(2027, 7, 8)))
        assertNull(engine.periodFor(LocalDate.of(2027, 7, 8)))
    }

    @Test
    fun `topic lists are complete`() {
        assertEquals(72, engine.allTopicItems("kpss").size)
        assertEquals(6, engine.allTopicItems("english").size)
        assertEquals(7, engine.allTopicItems("modeling").size)
        assertNotNull(engine.matchTopic("kpss", "Temel kavramlar"))
        assertNotNull(schedule.matchTopic("kpss", "Temel kavramlar"))
        assertEquals(72, schedule.allTopics("kpss").size)
        assertEquals(6, schedule.categoriesOf("kpss").size)
        // The project subject has an empty list of its own to add topics to.
        assertEquals(1, schedule.categoriesOf("project").size)
        // Deleting a subject hides its plan blocks.
        val noEnglish = Schedule(engine, preset.copy(subjects = preset.subjects.filter { it.id != "english" }))
        assertTrue(noEnglish.blocksOn(monday).none { it.subject == "english" })
    }

    @Test
    fun `alarm planner honours settings`() {
        val now = monday.atTime(8, 0)
        val events = AlarmPlanner.upcoming(schedule, AppSettings(), emptyMap(), emptyList(), now, limit = 3)
        assertEquals(AlarmType.PRE, events[0].type)
        assertEquals(monday.atTime(8, 55), events[0].triggerAt)
        assertEquals(AlarmType.START, events[1].type)
        assertEquals(AlarmType.PRE, events[2].type) // end notification 11:30 sorts after next heads-up 11:25

        val muted = AlarmPlanner.upcoming(
            schedule, AppSettings(mutedSubjects = setOf("kpss"), notifyMutedSubjects = setOf("kpss"), preAlerts = emptySet()),
            emptyMap(), emptyList(), now, limit = 1,
        )
        assertEquals("english", muted[0].subject)

        val key = "$monday#0"
        val skipped = mapOf(key to BlockLog(key, monday.toString(), 0, "kpss", BlockStatus.SKIPPED, 150))
        assertTrue(AlarmPlanner.upcoming(schedule, AppSettings(), skipped, emptyList(), now, limit = 2).none { it.slotIndex == 0 })

        // A started block gets no more start alarms or heads-ups, only its end.
        val started = mapOf(key to BlockLog(key, monday.toString(), 0, "kpss", BlockStatus.STARTED, 150))
        val forStarted = AlarmPlanner.eventsFor(schedule, AppSettings(), schedule.blocksOn(monday), started).filter { it.slotIndex == 0 }
        assertEquals(listOf(AlarmType.END), forStarted.map { it.type })
    }

    @Test
    fun `alarms and notifications are set up separately`() {
        val blocks = schedule.blocksOn(monday)
        // Two alarm times: both ring; the heads-up at the same minute is dropped.
        val two = AlarmPlanner.eventsFor(schedule, AppSettings(alarmLeads = setOf(0, 5), preAlerts = setOf(5, 30)), blocks, emptyMap()).filter { it.slotIndex == 0 }
        assertEquals(listOf(monday.atTime(8, 55), monday.atTime(9, 0)), two.filter { it.type == AlarmType.START }.map { it.triggerAt }.sorted())
        assertEquals(listOf(monday.atTime(8, 30)), two.filter { it.type == AlarmType.PRE }.map { it.triggerAt })
        assertEquals(5, two.first { it.triggerAt == monday.atTime(8, 55) }.leadMinutes)

        // Alarms off: notifications still come. Notifications off: alarms still ring.
        val onlyNotes = AlarmPlanner.eventsFor(schedule, AppSettings(alarmsEnabled = false), blocks, emptyMap())
        assertTrue(onlyNotes.isNotEmpty() && onlyNotes.none { it.rings })
        val onlyAlarms = AlarmPlanner.eventsFor(schedule, AppSettings(notificationsEnabled = false), blocks, emptyMap())
        assertTrue(onlyAlarms.isNotEmpty() && onlyAlarms.all { it.type == AlarmType.START })

        // A subject's own alarm times win over the general ones.
        val own = AlarmPlanner.eventsFor(schedule, AppSettings(subjectAlarmLeads = mapOf("kpss" to setOf(15))), blocks, emptyMap())
        assertEquals(listOf(monday.atTime(8, 45)), own.filter { it.slotIndex == 0 && it.type == AlarmType.START }.map { it.triggerAt })

        // End-of-block alarm: rings, unless another block's start alarm rings at that minute.
        val ends = AlarmPlanner.eventsFor(schedule, AppSettings(endRing = true), blocks, emptyMap())
        assertEquals(AlarmType.END, ends.first { it.slotIndex == 0 && it.triggerAt == monday.atTime(11, 30) }.type)
        assertEquals(AlarmType.END_RING, ends.first { it.slotIndex == 3 && it.triggerAt == monday.atTime(17, 30) }.type)
        val perSubject = AlarmPlanner.eventsFor(schedule, AppSettings(subjectEndRing = mapOf("project" to true)), blocks, emptyMap())
        assertEquals(listOf(3), perSubject.filter { it.type == AlarmType.END_RING }.map { it.slotIndex })
    }

    @Test
    fun `quiet sunday rings once and a break pauses the plan`() {
        val sun = engine.blocksOn(LocalDate.of(2026, 12, 20))
        val ev = AlarmPlanner.eventsFor(schedule, AppSettings(), sun, emptyMap())
        assertEquals(1, ev.size)
        assertEquals(AlarmType.QUIET, ev[0].type)

        val withBreak = Schedule(engine, preset.copy(breaks = listOf(dev.ihtiyar.tempo.data.db.BreakPeriod(1, "Uzun ara", "2027-05-22", "2027-11-07", "SKIP"))))
        assertTrue(withBreak.blocksOn(LocalDate.of(2027, 5, 27)).isEmpty())
        assertTrue(schedule.blocksOn(LocalDate.of(2027, 5, 27)).isNotEmpty())
    }

    @Test
    fun `clock export mirrors the ringing alarms`() {
        val dec = engine.periodFor(LocalDate.of(2026, 12, 8))!!
        val starts = ClockExporter.alarmsFor(dec, AppSettings()) { it }
        assertEquals(4, starts.size)
        assertTrue(DayOfWeek.SUNDAY in starts[0].days)
        assertTrue(DayOfWeek.SUNDAY !in starts[1].days)
        assertEquals(6, starts[3].days.size) // project: no Sunday block

        // Two early alarms per subject: two extra alarms per block, never on a quiet Sunday.
        val all = ClockExporter.alarmsFor(dec, AppSettings(alarmLeads = setOf(0, 5, 30))) { it }
        assertEquals(4 * 3, all.size)
        assertTrue(all.filter { it.kind == ClockKind.PRE }.none { DayOfWeek.SUNDAY in it.days })
        val first = all.filter { it.kind == ClockKind.PRE && it.label.contains(" ${starts[0].time} ") }.map { it.time }
        assertEquals(listOf(30L, 5L).map { starts[0].time.minusMinutes(it) }, first)

        // A per-subject override wins over the general setting; muted subjects get nothing.
        val own = AppSettings(alarmLeads = setOf(0, 5), subjectAlarmLeads = mapOf(starts[0].subject to setOf(0)), mutedSubjects = setOf(starts[1].subject))
        val o = ClockExporter.alarmsFor(dec, own) { it }
        assertTrue(o.none { it.subject == starts[0].subject && it.kind == ClockKind.PRE })
        assertTrue(o.none { it.subject == starts[1].subject })
        assertEquals(o.size, o.map { it.key }.toSet().size)

        // End alarms: the 11:30 end is dropped because the next block starts then.
        val ends = ClockExporter.alarmsFor(dec, AppSettings(endRing = true)) { it }.filter { it.kind == ClockKind.END }
        assertEquals(3, ends.size)
    }

    @Test
    fun `user edits, slot times and own blocks are applied`() {
        val dec = engine.periodFor(LocalDate.of(2026, 12, 8))!!
        val custom = preset.copy(
            subjects = preset.subjects + dev.ihtiyar.tempo.data.db.Subject("c:chem", "Kimya", 0xFF0891B2, 9),
            edits = listOf(
                CellEdit(dec.id, 1, 0, -1, topic = "Kendi konum"),
                CellEdit(dec.id, 1, 1, 0, hidden = true),
            ),
            slotTimes = listOf(SlotTime(dec.id, 2, "14:00", "15:30")),
            blocks = listOf(CustomBlock(7, "c:chem", "Mol", dayBit(DayOfWeek.MONDAY), "21:00", "21:30")),
        )
        val s = Schedule(engine, custom)
        val mon = s.blocksOn(monday)
        assertEquals("Kendi konum", mon.first().topic)
        assertTrue(mon.none { it.subject == "english" })
        assertEquals("14:00", mon.first { it.subject == "modeling" }.start.toString())
        assertEquals("Mol", mon.last().topic)
        assertEquals(1007, mon.last().slotIndex)
        // Second week: hidden edit was only for week 1, all-weeks topic edit still applies.
        val mon2 = s.blocksOn(monday.plusDays(7))
        assertTrue(mon2.any { it.subject == "english" })
        assertEquals("Kendi konum", mon2.first().topic)
        // Without the preset only the user's weekly blocks remain, forever.
        val own = Schedule(engine, custom, usePreset = false)
        assertEquals(listOf("Mol"), own.blocksOn(LocalDate.of(2030, 6, 3)).map { it.topic })
        assertEquals(null, own.end)
    }

    @Test
    fun `breaks feed the make-up list and postpone shifts the plan`() {
        val day = monday.plusDays(7)
        val br = dev.ihtiyar.tempo.data.db.BreakPeriod(1, "Grip", day.toString(), day.toString(), "MAKEUP")
        val s = Schedule(engine, preset.copy(breaks = listOf(br)))
        val data = Makeups.compute(s, emptyMap(), day.atTime(8, 0), day)
        // Monday 21 Dec: three blocks with week-specific topics; the weekly project block needs no decision.
        assertEquals(3, data.pending.size)
        assertEquals("EBOB-EKOK", data.pending.first { it.source.subject == "kpss" }.source.topic)
        // Next KPSS block after the break is Tuesday 22 Dec.
        val next = Makeups.nextSlotFor(s, "kpss", day.atTime(12, 0), emptySet())
        assertEquals(day.plusDays(1), next?.date)

        val shifted = Schedule(engine, preset.copy(breaks = listOf(br.copy(mode = "SHIFT"))))
        // Plan postponed by one day: Tuesday 22 Dec studies Monday 21 Dec's topics.
        assertEquals("EBOB-EKOK", shifted.blocksOn(day.plusDays(1)).first().topic)

        // A missed block (no status, ended > 1 h ago) is listed too.
        val missed = Makeups.compute(schedule, emptyMap(), monday.atTime(13, 30), monday)
        assertEquals(listOf("Temel kavramlar", "To be"), missed.items.map { it.source.topic })

        // So is a block that was started but never marked done; a finished one is not.
        val key = "$monday#0"
        val started = mapOf(key to BlockLog(key, monday.toString(), 0, "kpss", BlockStatus.STARTED, 150))
        assertEquals(listOf("Temel kavramlar", "To be"), Makeups.compute(schedule, started, monday.atTime(13, 30), monday).items.map { it.source.topic })
        val done = mapOf(key to BlockLog(key, monday.toString(), 0, "kpss", BlockStatus.DONE, 150))
        assertEquals(listOf("To be"), Makeups.compute(schedule, done, monday.atTime(13, 30), monday).items.map { it.source.topic })
    }

    @Test
    fun `periods can be edited, moved, deleted and created`() {
        val slots = dev.ihtiyar.tempo.data.plan.encodeSlots(listOf(dev.ihtiyar.tempo.data.plan.Slot("kpss", "10:00", "12:00")))
        val custom = preset.copy(
            periods = listOf(
                dev.ihtiyar.tempo.data.db.PeriodOverride("2026-12", deleted = true),
                dev.ihtiyar.tempo.data.db.PeriodOverride("u:1", "Kış kampı", "", "2026-12-08", "2027-01-07", slots = slots, custom = true),
            ),
            edits = listOf(CellEdit("u:1", 1, 0, -1, topic = "Paragraf")),
        )
        val s = Schedule(engine, custom)
        val mon = s.blocksOn(monday)
        assertEquals(listOf("Paragraf"), mon.map { it.topic })
        assertEquals("10:00", mon.first().start.toString())
        assertEquals(LocalDate.of(2026, 12, 8), s.startDate)
        // Moving the whole plan by whole weeks keeps weekdays: the first Monday's topics land on a Monday.
        val moved = Schedule(engine, preset, offsetDays = 28)
        assertEquals("Temel kavramlar", moved.blocksOn(monday.plusDays(28)).first().topic)
        // Moved to a Thursday: the first lessons move with it, and Sunday stays the light day.
        val thursday = Schedule(engine, preset, offsetDays = 2)
        fun topics(s: Schedule, d: LocalDate) = s.blocksOn(d).map { it.topic }
        assertEquals(topics(schedule, LocalDate.of(2026, 12, 8)), topics(thursday, LocalDate.of(2026, 12, 10)))
        assertEquals(topics(schedule, LocalDate.of(2026, 12, 9)), topics(thursday, LocalDate.of(2026, 12, 11)))
        assertEquals(topics(schedule, monday), topics(thursday, LocalDate.of(2026, 12, 16)))
        assertEquals(topics(schedule, LocalDate.of(2026, 12, 15)), topics(thursday, LocalDate.of(2026, 12, 17)))
        assertEquals(2, thursday.blocksOn(LocalDate.of(2026, 12, 13)).size)
    }
}
