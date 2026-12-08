package dev.ihtiyar.tempo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.alarm.ClockAlarm
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.screens.AlarmSettingsScreen
import dev.ihtiyar.tempo.ui.screens.Perm
import dev.ihtiyar.tempo.ui.screens.ProgramScreen
import dev.ihtiyar.tempo.ui.screens.ProgressScreen
import dev.ihtiyar.tempo.ui.screens.SettingsScreen
import dev.ihtiyar.tempo.ui.screens.TodayScreen
import dev.ihtiyar.tempo.ui.screens.TopicsScreen
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

enum class Tab { TODAY, PROGRAM, TOPICS, PROGRESS }
enum class Overlay { ALARMS, SETTINGS, SUBJECTS, NOTIFICATIONS, BREAKS, MAKEUP, PERMISSIONS }

/** Platform callbacks the UI needs from the hosting activity. */
interface Host {
    val language: String
    val versionName: String
    fun setLanguage(tag: String)
    fun fixPermission(p: Perm)
    fun fixAllPermissions()
    fun exportToClock(period: Period, alarms: List<ClockAlarm>)
    fun openClockApp()
    /** [subject] null picks the general alarm sound, otherwise that subject's own. */
    fun pickAlarmSound(current: String?, subject: String?)
    fun exportBackup()
    fun importBackup()
}

@Composable
fun TempoRoot(
    state: AppState,
    actions: AppActions,
    host: Host,
    initialTab: Tab = Tab.TODAY,
    initialOverlay: Overlay? = null,
) {
    val c = Tempo.colors
    var tab by rememberSaveable { androidx.compose.runtime.mutableStateOf(initialTab) }
    // Opened pages form a stack: Back returns to the previous page, not straight to the tab.
    var stackStr by rememberSaveable { androidx.compose.runtime.mutableStateOf(initialOverlay?.name.orEmpty()) }
    val stack = stackStr.split(',').filter { it.isNotEmpty() }.map { Overlay.valueOf(it) }
    val overlay = stack.lastOrNull()
    fun open(o: Overlay) { stackStr = (stack.filter { it != o } + o).joinToString(",") { it.name } }
    var breakPrefill by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<java.time.LocalDate?>(null) }
    fun back() {
        // Leaving Breaks (with the arrow or the system Back gesture) forgets the day it was opened for.
        if (overlay == Overlay.BREAKS) breakPrefill = null
        stackStr = stack.dropLast(1).joinToString(",") { it.name }
    }
    androidx.compose.runtime.LaunchedEffect(initialOverlay) { if (initialOverlay != null && overlay != initialOverlay) open(initialOverlay) }

    BackHandler(enabled = overlay != null || tab != Tab.TODAY) {
        if (overlay != null) back() else tab = Tab.TODAY
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val widthClass = dev.ihtiyar.tempo.ui.screens.widthClassOf(maxWidth)
    val wide = widthClass == dev.ihtiyar.tempo.ui.screens.WidthClass.EXPANDED
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSchedule provides state.schedule,
        dev.ihtiyar.tempo.ui.screens.LocalWidthClass provides widthClass,
    ) {
    if (state.settings.onboardingNeeded) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars),
        ) { dev.ihtiyar.tempo.ui.screens.OnboardingScreen(state, actions) }
        return@CompositionLocalProvider
    }
    dev.ihtiyar.tempo.ui.screens.TopicPromptHost(state, actions)
    val ease = FastOutSlowInEasing
    Box(Modifier.fillMaxSize().background(c.bg)) {
    // Layer 1: the tabs with the bottom bar (phones) or a side rail (large screens). Pages opened on top never
    // resize this layer, so coming back is just the page sliding away (no re-layout of the home screen).
    val tabs: @Composable (Modifier) -> Unit = { mod ->
        Box(mod.windowInsetsPadding(WindowInsets.statusBars)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally(tween(300, easing = ease)) { it / 8 * dir } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(tween(300, easing = ease)) { -it / 8 * dir } + fadeOut(tween(160)))
                },
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.TODAY -> TodayScreen(
                        state, actions,
                        onOpenAlarms = { open(Overlay.ALARMS) },
                        onOpenSettings = { open(Overlay.SETTINGS) },
                        onFixPermissions = host::fixAllPermissions,
                        onOpenMakeup = { open(Overlay.MAKEUP) },
                    )
                    Tab.PROGRAM -> ProgramScreen(state, actions, { d -> breakPrefill = d; open(Overlay.BREAKS) }, { open(Overlay.MAKEUP) })
                    Tab.TOPICS -> TopicsScreen(state, actions) { open(Overlay.SUBJECTS) }
                    Tab.PROGRESS -> ProgressScreen(state, actions)
                }
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            NavRail(tab, state.makeups.pending.size) { tab = it }
            tabs(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            tabs(Modifier.weight(1f).fillMaxWidth())
            BottomBar(tab, state.makeups.pending.size) { tab = it }
        }
    }

    // Layer 2: opened pages, stacked over the tabs (and the bottom bar).
    AnimatedContent(
        targetState = Screen(overlay, tab, stack.size, breakPrefill),
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val d1 = initialState.depth
            val d2 = targetState.depth
            // Pages are opaque and never fade: the page underneath stays fully drawn while the new one slides over
            // it (or the top one slides away), so the home screen never flashes through between two pages.
            // Deeper pages are drawn above shallower ones, so the page being left always stays on top when going back.
            val spec = if (d1 < d2 || (d1 == d2 && initialState.overlay != targetState.overlay)) {
                // Opening a page: it slides in from the right, over the current one.
                (slideInHorizontally(tween(320, easing = ease)) { it }) togetherWith
                    (slideOutHorizontally(tween(320, easing = ease)) { -it / 6 })
            } else {
                // Going back: the top page slides out to the right, revealing the previous one beneath it.
                ((slideInHorizontally(tween(320, easing = ease)) { -it / 6 }) togetherWith
                    (slideOutHorizontally(tween(320, easing = ease)) { it }))
            }
            spec.apply { targetContentZIndex = d2.toFloat() }
        },
        contentKey = { it.overlay },
        label = "page",
    ) { scr ->
        val o = scr.overlay
        if (o == null) {
            Box(Modifier.fillMaxSize())
            return@AnimatedContent
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                // Pages are opaque to touches: nothing reaches the tabs underneath.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            when (o) {
                Overlay.ALARMS -> AlarmSettingsScreen(
                    state, actions, { back() }, host::exportToClock, host::openClockApp,
                    onPickSound = { subject ->
                        host.pickAlarmSound(if (subject == null) state.settings.alarmSound else state.settings.soundFor(subject), subject)
                    },
                    onOpenPermissions = { open(Overlay.PERMISSIONS) },
                )
                Overlay.SETTINGS -> SettingsScreen(
                    state, actions, host.language, host.versionName, host::setLanguage,
                    onBack = { back() }, onOpenAlarms = { open(Overlay.ALARMS) },
                    onManageSubjects = { open(Overlay.SUBJECTS) },
                    onOpenNotifications = { open(Overlay.NOTIFICATIONS) },
                    onOpenBreaks = { breakPrefill = null; open(Overlay.BREAKS) },
                    onOpenPermissions = { open(Overlay.PERMISSIONS) },
                    onExport = host::exportBackup,
                    onImport = host::importBackup,
                )
                Overlay.SUBJECTS -> dev.ihtiyar.tempo.ui.screens.SubjectsScreen(state, actions) { back() }
                Overlay.NOTIFICATIONS -> dev.ihtiyar.tempo.ui.screens.NotificationsScreen(state, actions) { back() }
                Overlay.BREAKS -> dev.ihtiyar.tempo.ui.screens.BreaksScreen(state, actions, { back() }, scr.prefill)
                Overlay.MAKEUP -> dev.ihtiyar.tempo.ui.screens.MakeupScreen(state, actions) { back() }
                Overlay.PERMISSIONS -> dev.ihtiyar.tempo.ui.screens.PermissionsScreen(state, { back() }, host::fixPermission)
            }
        }
    }
    }
    }
    }
}

private data class Screen(val overlay: Overlay?, val tab: Tab, val depth: Int, val prefill: java.time.LocalDate? = null)

/** Vertical navigation for large screens, in the same style as the bottom bar. */
@Composable
private fun NavRail(selected: Tab, programBadge: Int, onSelect: (Tab) -> Unit) {
    val c = Tempo.colors
    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier
                .fillMaxHeight()
                .width(96.dp)
                .background(c.card)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tempo", Modifier.padding(bottom = 12.dp), style = TempoType.heading, color = c.text)
            RailItem(TempoIcons.Today, stringResource(R.string.tab_today), selected == Tab.TODAY) { onSelect(Tab.TODAY) }
            RailItem(TempoIcons.Calendar, stringResource(R.string.tab_program), selected == Tab.PROGRAM, programBadge) { onSelect(Tab.PROGRAM) }
            RailItem(TempoIcons.Checklist, stringResource(R.string.tab_topics), selected == Tab.TOPICS) { onSelect(Tab.TOPICS) }
            RailItem(TempoIcons.Chart, stringResource(R.string.tab_progress), selected == Tab.PROGRESS) { onSelect(Tab.PROGRESS) }
        }
        Box(Modifier.fillMaxHeight().width(1.dp).background(c.line))
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    Row { NavItem(icon, label, selected, badge, onClick) }
}

@Composable
private fun BottomBar(selected: Tab, programBadge: Int, onSelect: (Tab) -> Unit) {
    val c = Tempo.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.card)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Divider(Modifier.background(c.line))
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(TempoIcons.Today, stringResource(R.string.tab_today), selected == Tab.TODAY) { onSelect(Tab.TODAY) }
            NavItem(TempoIcons.Calendar, stringResource(R.string.tab_program), selected == Tab.PROGRAM, programBadge) { onSelect(Tab.PROGRAM) }
            NavItem(TempoIcons.Checklist, stringResource(R.string.tab_topics), selected == Tab.TOPICS) { onSelect(Tab.TOPICS) }
            NavItem(TempoIcons.Chart, stringResource(R.string.tab_progress), selected == Tab.PROGRESS) { onSelect(Tab.PROGRESS) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(icon: ImageVector, label: String, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    val c = Tempo.colors
    val fg by animateColorAsState(if (selected) c.text else c.text2, tween(150), label = "nav")
    val pill by animateColorAsState(if (selected) c.accentSoft else c.card.copy(alpha = 0f), tween(150), label = "navPill")
    Pressable(
        onClick = onClick,
        modifier = Modifier
            .weight(1f)
            .height(60.dp),
        shape = RoundedCornerShape(16.dp),
        role = Role.Tab,
        pressScale = 0.94f,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier
                    .background(pill, RoundedCornerShape(12.dp))
                    .size(width = 52.dp, height = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(22.dp), tint = if (selected) c.accent else fg)
                if (badge > 0) {
                    Text(
                        if (badge > 99) "99+" else "$badge",
                        Modifier
                            .align(Alignment.TopEnd)
                            .background(c.danger, androidx.compose.foundation.shape.CircleShape)
                            .padding(horizontal = 5.dp),
                        style = TempoType.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
            Text(
                label,
                style = TempoType.caption.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                color = fg,
            )
        }
    }
}
