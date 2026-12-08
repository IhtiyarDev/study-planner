package dev.ihtiyar.tempo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.ihtiyar.tempo.alarm.AlarmEvent
import dev.ihtiyar.tempo.alarm.AlarmPlanner
import dev.ihtiyar.tempo.alarm.AlarmScreen
import dev.ihtiyar.tempo.alarm.AlarmType
import dev.ihtiyar.tempo.alarm.ClockAlarm
import dev.ihtiyar.tempo.data.db.BlockLog
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.db.ExamScore
import dev.ihtiyar.tempo.data.db.TopicCheck
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.data.plan.PlanEngine
import dev.ihtiyar.tempo.data.plan.Schedule
import dev.ihtiyar.tempo.data.settings.AppSettings
import dev.ihtiyar.tempo.data.settings.ThemeMode
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.Host
import dev.ihtiyar.tempo.ui.NoActions
import dev.ihtiyar.tempo.ui.Overlay
import dev.ihtiyar.tempo.ui.PermissionState
import dev.ihtiyar.tempo.ui.Tab
import dev.ihtiyar.tempo.ui.TempoRoot
import dev.ihtiyar.tempo.ui.screens.Perm
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Renders every screen on the JVM (Robolectric native graphics) and writes PNGs to
 * app/build/outputs/roborazzi/. CI copies them into docs/screenshots for the README.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w392dp-h850dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** The sample plan; its Turkish lesson names are shown in English on the English screenshots. */
    private val engine: PlanEngine by lazy {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val text = ctx.assets.open("plan.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (!english) PlanEngine.parse(text) else {
            val en = Json.parseToJsonElement(javaClass.getResource("/plan_en.json")!!.readText(Charsets.UTF_8))
                .jsonObject.mapValues { it.value.jsonPrimitive.content }
            PlanEngine.parse(Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").replace(text) { m -> en[m.groupValues[1]]?.let { "\"$it\"" } ?: m.value })
        }
    }
    private val english: Boolean
        get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration.locales[0].language == "en"
    private val now = LocalDateTime.of(2026, 12, 14, 10, 18)

    private fun state(settings: AppSettings = AppSettings(), now: LocalDateTime = this.now): AppState {
        val checks = listOf(
            "kpss.math.1", "kpss.math.2", "kpss.math.3", "kpss.turkish.1", "kpss.turkish.2", "kpss.history.1",
            "modeling.1", "english.a1",
        ).associateWith { TopicCheck(it, true, extraDone = it == "modeling.1") }
        val today = now.toLocalDate()
        val logs = generateSequence(engine.planStart) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList().flatMap { date ->
            // Earlier days: mostly done. Today: blocks that have already ended.
            engine.blocksOn(date).filterIndexed { i, b -> if (date == today) !b.endAt.isAfter(now) else date.dayOfMonth % 4 != 0 || i < 3 }.map { b ->
                BlockLog(b.key, date.toString(), b.slotIndex, b.subject, BlockStatus.DONE, b.minutes)
            }
        }.associateBy { it.key }
        val examNames = mapOf(
            "Genel Yetenek" to "General ability", "Genel Kültür" to "General knowledge", "Türkçe" to "Turkish", "Matematik" to "Math",
            "Tarih" to "History", "Coğrafya" to "Geography", "Vatandaşlık" to "Civics", "Güncel" to "Current affairs",
        )
        val kpss = dev.ihtiyar.tempo.data.exam.ExamPresets.byId("kpss_gygk")!!.let { t ->
            if (!english) t else t.copy(
                sections = t.sections.map { sec -> sec.copy(name = examNames.getValue(sec.name), subjects = sec.subjects.map { it.copy(name = examNames.getValue(it.name)) }) },
                levels = listOf("Bachelor (P3)", "Associate (P93)", "High school (P94)"),
            )
        }
        val exams = listOf(
            listOf(20, 14, 15, 9, 5, 3), listOf(21, 15, 16, 10, 5, 4), listOf(22, 14, 18, 11, 6, 3), listOf(23, 17, 17, 12, 6, 4),
            listOf(24, 18, 19, 12, 7, 4), listOf(24, 20, 20, 13, 7, 5), listOf(25, 21, 21, 14, 8, 5),
        ).mapIndexed { i, d ->
            val subs = kpss.sections.flatMap { sec -> sec.subjects.map { sec to it } }
            val rs = subs.mapIndexed { j, (sec, sub) -> dev.ihtiyar.tempo.data.exam.ExamResult(sec.name, sub.name, sub.questions, d[j], ((sub.questions - d[j]) / 2).coerceAtLeast(0)) }
            ExamScore(
                i + 1L, now.toLocalDate().minusDays(7L * (6 - i) + 2).toString(), rs.sumOf { it.net(4.0) ?: 0.0 },
                note = if (i == 6) (if (english) "Ran out of time on the paragraph questions." else "Paragraf sorularında süre yetmedi.") else "", templateId = "kpss_gygk",
                title = (if (english) "Mock exam" else "Deneme") + " ${i + 1}", level = kpss.levels.first(), results = dev.ihtiyar.tempo.data.exam.encodeResults(rs),
            )
        }
        return AppState(
            schedule = Schedule(engine, dev.ihtiyar.tempo.data.plan.PresetSeeder.content(engine)),
            now = now,
            settings = settings,
            logs = logs,
            checks = checks,
            exams = exams,
            upcoming = AlarmPlanner.upcoming(Schedule(engine, dev.ihtiyar.tempo.data.plan.PresetSeeder.content(engine)), settings, logs, emptyList(), now, limit = 16),
            permissions = PermissionState(),
            examTemplates = dev.ihtiyar.tempo.data.exam.ExamPresets.all.map { if (it.id == kpss.id) kpss else it },
        )
    }

    private val host = object : Host {
        override val language = "en"
        override val versionName = "1.0.0"
        override fun setLanguage(tag: String) {}
        override fun fixPermission(p: Perm) {}
        override fun fixAllPermissions() {}
        override fun exportToClock(period: Period, alarms: List<ClockAlarm>) {}
        override fun openClockApp() {}
        override fun pickAlarmSound(current: String?, subject: String?) {}
        override fun exportBackup() {}
        override fun importBackup() {}
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            TempoTheme(dark) {
                Box(Modifier.fillMaxSize().background(Tempo.colors.bg)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("$name.png")
    }

    @Test fun today() = shot("today") { TempoRoot(state(), NoActions, host) }

    @Test fun todayDark() = shot("today_dark", dark = true) { TempoRoot(state(AppSettings(theme = ThemeMode.DARK)), NoActions, host) }

    @Test fun program() = shot("program") { TempoRoot(state(), NoActions, host, initialTab = Tab.PROGRAM) }

    @Test fun programDark() = shot("program_dark", dark = true) { TempoRoot(state(), NoActions, host, initialTab = Tab.PROGRAM) }

    @Test fun topics() = shot("topics") { TempoRoot(state(), NoActions, host, initialTab = Tab.TOPICS) }

    @Test fun progress() = shot("progress") {
        TempoRoot(state(now = LocalDateTime.of(2026, 12, 18, 21, 0)), NoActions, host, initialTab = Tab.PROGRESS)
    }

    @Test fun subjects() = shot("subjects") { TempoRoot(state(), NoActions, host, initialOverlay = Overlay.SUBJECTS) }

    @Test fun settingsLight() = shot("settings") { TempoRoot(state(), NoActions, host, initialOverlay = Overlay.SETTINGS) }

    @Test fun alarms() = shot("alarms") { TempoRoot(state(), NoActions, host, initialOverlay = Overlay.ALARMS) }

    @Test fun settings() = shot("settings_dark", dark = true) {
        TempoRoot(state(AppSettings(theme = ThemeMode.DARK)), NoActions, host, initialOverlay = Overlay.SETTINGS)
    }

    @Test fun alarm() = shot("alarm", dark = true) {
        val b = engine.blocksOn(now.toLocalDate())[3]
        AlarmScreen(
            e = AlarmEvent(AlarmType.START, b.date, b.slotIndex, b.subject, b.topic, b.start, b.end, b.startAt),
            week = 0,
            detail = b.topic,
            prev = engine.blocksOn(now.toLocalDate())[2],
            prevChecked = true,
            onTogglePrev = {}, onStart = {}, onSnooze = {}, onSkip = {},
        )
    }

    @Test fun exams() = shot("exams") {
        val st = state()
        dev.ihtiyar.tempo.ui.screens.ScreenColumn(gap = 12.dp) {
            dev.ihtiyar.tempo.ui.screens.ExamsSection(st, NoActions, initialOpen = st.exams.last().id)
        }
    }

    /** Dialogs and bottom sheets live in their own windows, so capture the whole screen. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun screenShot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            TempoTheme(dark) {
                Box(Modifier.fillMaxSize().background(Tempo.colors.bg)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        captureScreenRoboImage("$name.png")
    }

    @Test fun examEntry() = screenShot("exam_entry") {
        val st = state()
        TempoRoot(st, NoActions, host, initialTab = Tab.PROGRESS)
        dev.ihtiyar.tempo.ui.screens.ExamEntrySheet(st, NoActions, st.examTemplates.first { it.id == "kpss_gygk" }, st.exams.last()) {}
    }

    @Test fun topicPrompt() = screenShot("topic_prompt") {
        val b = engine.blocksOn(now.toLocalDate()).first { it.subject == "kpss" }.copy(topicId = "kpss.math.2")
        TempoRoot(state().copy(topicPrompts = listOf(b)), NoActions, host)
    }

    private val tabletNow = LocalDateTime.of(2026, 12, 17, 14, 20)

    // ---- Tablets: 10" portrait (800×1280 dp) and landscape (1280×800 dp)
    @Config(qualifiers = "en-w800dp-h1280dp-port-xhdpi")
    @Test fun tabletToday() = shot("tablet_today") { TempoRoot(state(now = tabletNow), NoActions, host) }

    @Config(qualifiers = "en-w800dp-h1280dp-port-xhdpi")
    @Test fun tabletProgram() = shot("tablet_program") { TempoRoot(state(now = tabletNow), NoActions, host, initialTab = Tab.PROGRAM) }

    @Config(qualifiers = "en-w800dp-h1280dp-port-xhdpi")
    @Test fun tabletProgress() = shot("tablet_progress") { TempoRoot(state(now = tabletNow), NoActions, host, initialTab = Tab.PROGRESS) }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletTodayLand() = shot("tablet_today_land") { TempoRoot(state(now = tabletNow), NoActions, host) }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletProgramLand() = shot("tablet_program_land") { TempoRoot(state(now = tabletNow), NoActions, host, initialTab = Tab.PROGRAM) }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletProgressLand() = shot("tablet_progress_land") { TempoRoot(state(now = tabletNow), NoActions, host, initialTab = Tab.PROGRESS) }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletTopicsLand() = shot("tablet_topics_land") { TempoRoot(state(now = tabletNow), NoActions, host, initialTab = Tab.TOPICS) }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletSettingsLand() = shot("tablet_settings_land", dark = true) {
        TempoRoot(state(AppSettings(theme = ThemeMode.DARK)), NoActions, host, initialOverlay = Overlay.SETTINGS)
    }

    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    @Test fun tabletAlarmLand() = shot("tablet_alarm_land", dark = true) {
        val b = engine.blocksOn(now.toLocalDate())[3]
        AlarmScreen(
            e = AlarmEvent(AlarmType.START, b.date, b.slotIndex, b.subject, b.topic, b.start, b.end, b.startAt),
            week = 0, detail = b.topic, prev = engine.blocksOn(now.toLocalDate())[2], prevChecked = true,
            onTogglePrev = {}, onStart = {}, onSnooze = {}, onSkip = {},
        )
    }
}
