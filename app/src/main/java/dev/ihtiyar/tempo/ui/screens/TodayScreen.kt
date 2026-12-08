package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import dev.ihtiyar.tempo.ui.subjectColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.IconBox
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.ProgressBar
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.dateLong
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.durationLabel
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Inter
import dev.ihtiyar.tempo.ui.theme.SpaceGrotesk
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.Duration
import java.time.temporal.ChronoUnit

@Composable
fun TodayScreen(
    state: AppState,
    actions: AppActions,
    onOpenAlarms: () -> Unit,
    onOpenSettings: () -> Unit,
    onFixPermissions: () -> Unit,
    onOpenMakeup: () -> Unit = {},
) {
    val c = Tempo.colors
    val engine = state.engine
    val today = state.today
    val schedule = state.schedule
    val beforeStart = schedule.usePreset && today.isBefore(schedule.startDate) && schedule.blocksOn(today).isEmpty()
    val period = schedule.periodFor(today)
    val week = period?.let { schedule.weekIndex(it, today) }
    val blocks = if (beforeStart) schedule.blocksOn(schedule.startDate) else schedule.blocksOn(today)
    val now = state.now
    val next = if (beforeStart) blocks.firstOrNull() else blocks.firstOrNull { it.startAt.isAfter(now) }
    // The block running now, or the next one when it was started early ("Start now").
    val current = if (beforeStart) null else blocks.firstOrNull { !now.isBefore(it.startAt) && now.isBefore(it.endAt) }
        ?: next?.takeIf { state.status(it) == BlockStatus.STARTED }
    var sheetFor by remember { mutableStateOf<Block?>(null) }

    // Large screens: status on the left, the day's flow on the right.
    TwoPane(gap = 14.dp, leftWeight = 1f, rightWeight = 1.1f, left = {
        // Header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                val line = buildString {
                    append(dateLong(today))
                    if (week != null) append(" · ").append(stringResource(R.string.week_n, week + 1))
                }
                Text(line, style = TempoType.caption.copy(fontSize = 13.sp), color = c.text2)
                Text(stringResource(R.string.tab_today), style = TempoType.display, color = c.text)
            }
            IconBox(TempoIcons.Settings, stringResource(R.string.settings_title), onOpenSettings)
        }

        if (!state.permissions.allGood) {
            Banner(
                icon = TempoIcons.Shield,
                text = stringResource(R.string.perm_banner),
                action = stringResource(R.string.perm_fix),
                onClick = onFixPermissions,
            )
        }

        val pendingMk = state.makeups.pending
        if (pendingMk.isNotEmpty()) {
            val oldest = java.time.temporal.ChronoUnit.DAYS.between(pendingMk.minOf { it.source.date }, today).toInt()
            Pressable(
                onClick = onOpenMakeup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                color = c.warnBg, border = BorderStroke(1.dp, c.warnLine), overlay = c.warnText,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(TempoIcons.Hourglass, null, Modifier.size(22.dp), tint = c.warnIcon)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.n_topics_waiting, pendingMk.size), style = TempoType.label, color = c.warnText)
                        if (oldest > 0) Text(stringResource(R.string.oldest_days, oldest), style = TempoType.caption, color = c.warnText)
                    }
                    Text(stringResource(R.string.open_list), style = TempoType.label, color = c.warnIcon)
                }
            }
        }

        val todayBreak = schedule.breakOn(today)
        when {
            todayBreak != null -> BreakTodayCard(todayBreak)
            beforeStart -> CountdownCard(state)
            period == null && schedule.isGap(today) && blocks.isEmpty() -> LongBreakCard(state)
            current != null -> ActiveCard(state, current, actions)
            next != null -> NextCard(state, next, actions)
            blocks.isNotEmpty() -> DayDoneCard(state, blocks)
            else -> FreeDayCard()
        }

        val alarm = state.upcoming.firstOrNull { it.rings }
        if (alarm != null && state.settings.alarmsEnabled) {
            Pressable(
                onClick = onOpenAlarms,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = c.warnBg,
                border = BorderStroke(1.dp, c.warnLine),
                overlay = c.warnText,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(TempoIcons.Alarm, null, Modifier.size(20.dp), tint = c.warnIcon)
                    val sameDay = alarm.triggerAt.toLocalDate() == today
                    val time = if (sameDay) alarm.triggerAt.toLocalTime().hm() else "${dev.ihtiyar.tempo.ui.dateShort(alarm.triggerAt.toLocalDate())} ${alarm.triggerAt.toLocalTime().hm()}"
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.next_alarm, time)) }
                            append(" · ${subjectLabel(alarm.subject)} — ${alarm.topic}")
                        },
                        Modifier.weight(1f),
                        style = TempoType.body,
                        color = c.warnText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        alarmKindLabel(alarm),
                        style = TempoType.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = c.warnIcon,
                    )
                }
            }
        }

        if (isWide && !beforeStart) {
            TodayProgressCard(state, blocks)
            WeekCard(state)
        }
    }, right = {
        if (blocks.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    if (beforeStart) stringResource(R.string.first_day_flow) else stringResource(R.string.day_flow),
                    Modifier.weight(1f), style = TempoType.section, color = c.text,
                )
                Text(
                    stringResource(R.string.day_summary, durationLabel(blocks.sumOf { it.minutes }, compact = false), blocks.size),
                    style = TempoType.caption.copy(fontSize = 13.sp), color = c.text2,
                )
            }
            TempoCard(padding = PaddingValues(0.dp)) {
                blocks.forEachIndexed { i, b ->
                    if (i > 0) dev.ihtiyar.tempo.ui.components.Divider()
                    BlockRow(state, b, isCurrent = b == current, enabled = !beforeStart) { sheetFor = b }
                }
            }
        }
        if (isWide) TomorrowCard(state, if (beforeStart) schedule.startDate else today.plusDays(1))
    })

    sheetFor?.let { b ->
        BlockDialog(b, state.status(b), state.makeups.plannedFor(b), actions, onDismiss = { sheetFor = null }) { st ->
            actions.markBlock(b, st)
            sheetFor = null
        }
    }
}

/** Large screens: how today is going (blocks and time). */
@Composable
private fun TodayProgressCard(state: AppState, blocks: List<Block>) {
    val c = Tempo.colors
    val done = blocks.filter { state.status(it) == BlockStatus.DONE }
    val planned = blocks.sumOf { it.minutes }
    val studied = done.sumOf { it.minutes }
    TempoCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.today_progress), style = TempoType.section, color = c.text)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("${done.size} / ${blocks.size}", style = TempoType.number, color = c.text)
                Text(stringResource(R.string.blocks_done), style = TempoType.caption, color = c.text2)
            }
            Column(Modifier.weight(1f)) {
                Text(durationLabel(studied), style = TempoType.number, color = c.text)
                Text(stringResource(R.string.studied_of, durationLabel(planned)), style = TempoType.caption, color = c.text2)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // One segment per block, coloured once it's done.
            blocks.forEach { b ->
                val ok = state.status(b) == BlockStatus.DONE
                Box(
                    Modifier.weight(b.minutes.coerceAtLeast(15).toFloat()).height(8.dp)
                        .background(if (ok) subjectColor(b.subject) else c.track, RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

/** Large screens: this week's studied vs planned time, one bar per day. */
@Composable
private fun WeekCard(state: AppState) {
    val c = Tempo.colors
    val today = state.today
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val days = (0L..6L).map { monday.plusDays(it) }
    val data = days.map { d ->
        val bl = state.schedule.blocksOn(d)
        bl.sumOf { it.minutes } to bl.filter { state.status(it) == BlockStatus.DONE }.sumOf { it.minutes }
    }
    val max = data.maxOf { it.first }.coerceAtLeast(60)
    val totalDone = data.sumOf { it.second }
    val totalPlan = data.sumOf { it.first }
    TempoCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.this_week), Modifier.weight(1f), style = TempoType.section, color = c.text)
            Text("${durationLabel(totalDone)} / ${durationLabel(totalPlan)}", style = TempoType.caption.copy(fontSize = 13.sp), color = c.text2)
        }
        Row(
            Modifier.fillMaxWidth().height(150.dp).padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom,
        ) {
            days.forEachIndexed { i, d ->
                val (plan, done) = data[i]
                val isToday = d == today
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        val planF = plan / max.toFloat()
                        Box(Modifier.fillMaxWidth(0.62f).fillMaxHeight(planF.coerceAtLeast(0.02f)).background(c.track, RoundedCornerShape(6.dp)))
                        if (done > 0) {
                            Box(
                                Modifier.fillMaxWidth(0.62f).fillMaxHeight((done / max.toFloat()).coerceAtLeast(0.02f))
                                    .background(if (isToday) c.accent else c.text2, RoundedCornerShape(6.dp)),
                            )
                        }
                    }
                    Text(
                        dev.ihtiyar.tempo.ui.dayShort(d.dayOfWeek), Modifier.padding(top = 6.dp),
                        style = TempoType.caption.copy(fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium),
                        color = if (isToday) c.accent else c.text2,
                    )
                }
            }
        }
    }
}

/** Large screens: a read-only look at the next day's blocks. */
@Composable
private fun TomorrowCard(state: AppState, date: java.time.LocalDate) {
    val c = Tempo.colors
    val blocks = state.schedule.blocksOn(date)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
        Text(stringResource(R.string.tomorrow_title), Modifier.weight(1f), style = TempoType.section, color = c.text)
        Text(dateLong(date), style = TempoType.caption.copy(fontSize = 13.sp), color = c.text2)
    }
    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        if (blocks.isEmpty()) {
            Text(stringResource(R.string.no_blocks_tomorrow), Modifier.padding(14.dp), style = TempoType.body, color = c.text2)
        }
        blocks.forEachIndexed { i, b ->
            if (i > 0) dev.ihtiyar.tempo.ui.components.Divider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(b.start.hm(), Modifier.width(48.dp), style = TempoType.label, color = c.text2)
                ColorBar(subjectColor(b.subject), 28.dp)
                Column(Modifier.weight(1f)) {
                    Text(subjectLabel(b.subject), style = TempoType.caption, color = c.text2)
                    Text(b.topic, style = TempoType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BreakTodayCard(b: dev.ihtiyar.tempo.data.db.BreakPeriod) {
    val c = Tempo.colors
    HeroCard {
        HeroChip(stringResource(R.string.chip_break_day), c.heroBorder)
        Text(b.name, style = TempoType.title, color = c.heroText)
        val end = java.time.LocalDate.parse(b.end)
        Text(
            if (b.yearly) stringResource(R.string.every_year) else stringResource(R.string.break_until, dateMedium(end)),
            style = TempoType.body, color = c.heroText2,
        )
        if (b.note.isNotBlank()) Text(b.note, style = TempoType.body, color = c.heroText2)
    }
}

@Composable
private fun BlockRow(state: AppState, b: Block, isCurrent: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Tempo.colors
    val st = state.status(b)
    val color = subjectColor(b.subject)
    Pressable(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp), pressScale = 1f) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(b.start.hm(), Modifier.width(44.dp), style = TempoType.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = c.text2)
            ColorBar(if (st == BlockStatus.SKIPPED) c.muted else color)
            Column(Modifier.weight(1f)) {
                Text("${subjectLabel(b.subject)} · ${durationLabel(b.minutes)}", style = TempoType.caption, color = c.text2)
                Text(
                    b.topic, style = TempoType.bodyStrong,
                    color = if (st == BlockStatus.DONE || st == BlockStatus.SKIPPED) c.text2 else c.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                state.makeups.plannedFor(b).forEach { m ->
                    Text(
                        "+ " + stringResource(R.string.makeup_prefix, m.source.topic), style = TempoType.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = c.warnIcon, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val (label, lc) = when {
                st == BlockStatus.DONE -> stringResource(R.string.state_done) to c.success
                st == BlockStatus.SKIPPED -> stringResource(R.string.state_skipped) to c.muted
                isCurrent -> stringResource(R.string.state_now) to color
                st == BlockStatus.STARTED && state.now.isAfter(b.endAt) -> stringResource(R.string.state_unfinished) to c.warnIcon
                st == BlockStatus.STARTED -> stringResource(R.string.state_started) to color
                state.now.isAfter(b.endAt) -> stringResource(R.string.state_missed) to c.muted
                else -> b.start.hm() to c.text2
            }
            Text(label, style = TempoType.caption.copy(fontWeight = FontWeight.SemiBold), color = lc)
        }
    }
}

@Composable
private fun HeroCard(content: @Composable () -> Unit) {
    val c = Tempo.colors
    TempoCard(
        Modifier.fillMaxWidth(), padding = PaddingValues(18.dp), color = c.hero,
        border = if (c.dark) c.line else null, radius = 22.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun HeroChip(text: String, color: Color) {
    Text(
        text.uppercase(),
        Modifier
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = TempoType.overline.copy(letterSpacing = 0.8.sp),
        color = Color.White,
    )
}

@Composable
private fun ActiveCard(state: AppState, b: Block, actions: AppActions) {
    val c = Tempo.colors
    val accent = subjectColor(b.subject)
    val total = Duration.between(b.startAt, b.endAt).seconds.toFloat()
    val elapsed = Duration.between(b.startAt, state.now).seconds.toFloat()
    val left = ChronoUnit.MINUTES.between(state.now, b.endAt).toInt() + 1
    val st = state.status(b)
    val onBreak = state.breakStartedAt != null
    val match = state.schedule.matchTopic(b.subject, b.topic)
    HeroCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                HeroChip(
                    if (onBreak) stringResource(R.string.chip_break) else stringResource(R.string.chip_now, subjectLabel(b.subject)),
                    if (onBreak) c.heroBorder else accent,
                )
            }
            Text("${b.start.hm()} – ${b.end.hm()}", style = TempoType.caption.copy(fontSize = 13.sp), color = c.heroText2)
        }
        Column {
            Text(b.topic, style = TempoType.title, color = c.heroText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = match?.let { (cat, item) -> listOf(cat, item.details).filter { it.isNotBlank() }.joinToString(" · ") }
                ?: state.schedule.periodFor(b.date)?.let { p -> p.subtitle.ifBlank { p.title } }
            if (!sub.isNullOrBlank()) {
                Text(sub, style = TempoType.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Normal), color = c.heroText2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        ProgressBar((elapsed / total).coerceIn(0f, 1f), accent, c.heroTrack)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    if (st == BlockStatus.DONE) {
                        withStyle(SpanStyle(fontFamily = SpaceGrotesk, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)) {
                            append(stringResource(R.string.topic_done_short))
                        }
                    } else {
                        withStyle(SpanStyle(fontFamily = SpaceGrotesk, fontSize = 20.sp, fontWeight = FontWeight.Bold)) {
                            append(durationLabel(left, compact = false))
                        }
                        append(" ")
                        append(stringResource(R.string.left))
                    }
                },
                Modifier.weight(1f),
                style = TempoType.body.copy(fontFamily = Inter),
                color = c.heroText,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TempoButton(
                    if (onBreak) stringResource(R.string.resume) else stringResource(R.string.take_break),
                    actions::toggleBreak, kind = ButtonKind.OnHeroOutline,
                )
                if (st != BlockStatus.DONE) {
                    TempoButton(stringResource(R.string.topic_done), { actions.markBlock(b, BlockStatus.DONE) }, kind = ButtonKind.OnHeroSolid)
                } else {
                    TempoButton(stringResource(R.string.undo), { actions.markBlock(b, BlockStatus.STARTED) }, kind = ButtonKind.OnHeroSolid)
                }
            }
        }
    }
}

@Composable
private fun NextCard(state: AppState, b: Block, actions: AppActions) {
    val c = Tempo.colors
    val accent = subjectColor(b.subject)
    val mins = ChronoUnit.MINUTES.between(state.now, b.startAt).toInt() + 1
    HeroCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { HeroChip(stringResource(R.string.chip_next, subjectLabel(b.subject)), accent) }
            Text("${b.start.hm()} – ${b.end.hm()}", style = TempoType.caption.copy(fontSize = 13.sp), color = c.heroText2)
        }
        Text(b.topic, style = TempoType.title, color = c.heroText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.starts_in, durationLabel(mins, compact = false)),
                Modifier.weight(1f), style = TempoType.body, color = c.heroText2,
            )
            TempoButton(stringResource(R.string.start_now), { actions.markBlock(b, BlockStatus.STARTED) }, kind = ButtonKind.OnHeroSolid, icon = TempoIcons.Today)
        }
    }
}

@Composable
private fun DayDoneCard(state: AppState, blocks: List<Block>) {
    val c = Tempo.colors
    val done = blocks.count { state.status(it) == BlockStatus.DONE }
    HeroCard {
        HeroChip(stringResource(R.string.chip_day_done), c.success)
        Text(stringResource(R.string.day_done_title), style = TempoType.title, color = c.heroText)
        Text(stringResource(R.string.day_done_text, done, blocks.size), style = TempoType.body, color = c.heroText2)
        ProgressBar(done / blocks.size.toFloat(), c.success, c.heroTrack)
    }
}

@Composable
private fun FreeDayCard() {
    val c = Tempo.colors
    HeroCard {
        HeroChip(stringResource(R.string.chip_free), c.heroBorder)
        Text(stringResource(R.string.free_day_title), style = TempoType.title, color = c.heroText)
        Text(stringResource(R.string.free_day_text), style = TempoType.body, color = c.heroText2)
    }
}

@Composable
private fun CountdownCard(state: AppState) {
    val c = Tempo.colors
    val days = ChronoUnit.DAYS.between(state.today, state.schedule.startDate).toInt()
    HeroCard {
        HeroChip(stringResource(R.string.chip_soon), c.accent)
        Text(stringResource(R.string.countdown_title, days), style = TempoType.title, color = c.heroText)
        Text(stringResource(R.string.countdown_text, dateMedium(state.schedule.startDate)), style = TempoType.body, color = c.heroText2)
    }
}

@Composable
fun LongBreakCard(state: AppState) {
    val c = Tempo.colors
    HeroCard {
        HeroChip(stringResource(R.string.chip_long_break), subjectColor("review"))
        Text(stringResource(R.string.long_break_title), style = TempoType.title, color = c.heroText)
        state.engine.plan.longBreak.notes.forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(subjectColor(n.subject)))
                Text("${subjectLabel(n.subject)}: ${n.text}", style = TempoType.body, color = c.heroText2)
            }
        }
    }
}

@Composable
fun Banner(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, action: String, onClick: () -> Unit) {
    val c = Tempo.colors
    Pressable(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = c.accentSoft, border = BorderStroke(1.dp, c.accent.copy(alpha = 0.3f)), overlay = c.accent,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = c.accent)
            Text(text, Modifier.weight(1f), style = TempoType.body, color = c.text)
            Text(action, style = TempoType.label, color = c.accent)
        }
    }
}

@Composable
private fun BlockDialog(
    b: Block,
    status: BlockStatus?,
    makeups: List<dev.ihtiyar.tempo.data.plan.MakeupItem>,
    actions: AppActions,
    onDismiss: () -> Unit,
    onPick: (BlockStatus?) -> Unit,
) {
    dev.ihtiyar.tempo.ui.components.TempoDialog(
        title = b.topic,
        subtitle = "${subjectLabel(b.subject)} · ${b.start.hm()} – ${b.end.hm()}",
        onDismiss = onDismiss,
        dismiss = { TempoButton(stringResource(R.string.close), onDismiss, kind = ButtonKind.Ghost) },
    ) {
        makeups.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.makeup_prefix, m.source.topic), Modifier.weight(1f), style = TempoType.bodyStrong, color = Tempo.colors.warnIcon)
                TempoButton(stringResource(R.string.makeup_done), { actions.setMakeupState(listOf(m.key), "DONE") }, kind = ButtonKind.Soft, height = 36.dp)
            }
        }
        TempoButton(stringResource(R.string.mark_done), { onPick(BlockStatus.DONE) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = TempoIcons.Check, height = 48.dp)
        TempoButton(stringResource(R.string.mark_started), { onPick(BlockStatus.STARTED) }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 48.dp)
        TempoButton(stringResource(R.string.mark_skipped), { onPick(BlockStatus.SKIPPED) }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = TempoIcons.Skip, height = 48.dp)
        if (status != null) {
            TempoButton(stringResource(R.string.mark_reset), { onPick(null) }, Modifier.fillMaxWidth(), kind = ButtonKind.Ghost)
        }
    }
}
