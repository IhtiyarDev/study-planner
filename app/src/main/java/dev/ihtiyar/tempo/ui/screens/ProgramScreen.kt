package dev.ihtiyar.tempo.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.CustomBlock
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.data.plan.dayBit
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.Segmented
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.components.TimeField
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.dayShort
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.periodTitle
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Program pages: every plan period, the longBreak-service gap, or a single weekly page. */
private sealed interface Page {
    data class Of(val index: Int, val period: Period) : Page
    data object LongBreak : Page
    data object Weekly : Page
}

private fun pages(state: AppState): List<Page> {
    val ps = state.schedule.periods
    if (ps.isEmpty()) return listOf(Page.Weekly)
    val list = mutableListOf<Page>()
    ps.forEachIndexed { i, p ->
        list += Page.Of(i, p.period)
        val next = ps.getOrNull(i + 1)
        if (next != null && p.end.plusDays(1).isBefore(next.start)) list += Page.LongBreak
    }
    return list
}

/** What the edit dialog is open for. */
private sealed interface EditTarget {
    data class Preset(val period: Period, val day: DayOfWeek, val week: Int, val slot: Int, val block: Block?) : EditTarget
    data class Custom(val block: CustomBlock?, val day: DayOfWeek, val periodId: String?) : EditTarget
}

@Composable
fun ProgramScreen(state: AppState, actions: AppActions, onOpenBreaks: (LocalDate?) -> Unit = {}, onOpenMakeup: () -> Unit = {}) {
    val c = Tempo.colors
    val engine = state.engine
    val schedule = state.schedule
    val all = pages(state)
    val initial = run {
        val pid = schedule.periodFor(state.today)?.id
        when {
            pid != null -> all.indexOfFirst { it is Page.Of && it.period.id == pid }
            schedule.isGap(state.today) -> all.indexOf(Page.LongBreak)
            else -> 0
        }.coerceAtLeast(0)
    }
    var pageIdx by rememberSaveable(schedule.periods.size) { mutableIntStateOfCompat(initial) }
    var editPeriod by remember { mutableStateOf<String?>(null) }
    var addPeriod by remember { mutableStateOf(false) }
    val page = all[pageIdx.coerceIn(0, all.lastIndex)]
    val todayPeriod = schedule.periodFor(state.today)
    var week by rememberSaveable { mutableIntStateOfCompat(todayPeriod?.let { schedule.weekIndex(it, state.today) } ?: 0) }
    var day by rememberSaveable { mutableIntStateOfCompat(state.today.dayOfWeek.value) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    var forward by remember { mutableStateOf(true) }

    val wide = isWide
    // Large screens: period, week and day pickers on the left, that day's blocks on the right.
    TwoPane(gap = 12.dp, leftWeight = 1f, rightWeight = 1.1f, left = {
        Text(stringResource(R.string.tab_program), style = TempoType.display, color = c.text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TempoButton(
                stringResource(R.string.breaks) + " · ${schedule.custom.breaks.size}", { onOpenBreaks(null) },
                Modifier.weight(1f), kind = ButtonKind.Outline, icon = TempoIcons.Plane, height = 44.dp,
            )
            val waiting = state.makeups.pending.size
            TempoButton(
                stringResource(R.string.makeup_title) + if (waiting > 0) " · $waiting" else "", onOpenMakeup,
                Modifier.weight(1f), kind = if (waiting > 0) ButtonKind.Soft else ButtonKind.Outline, icon = TempoIcons.Hourglass, height = 44.dp,
            )
        }

        if (page != Page.Weekly) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.card)
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavArrow(TempoIcons.ChevronLeft, stringResource(R.string.prev_period), enabled = pageIdx > 0) { forward = false; pageIdx--; week = 0 }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val (title, sub) = when (page) {
                        is Page.Of -> {
                            val (s, e) = schedule.range(page.period)
                            (schedule.eff(page.period)?.title?.takeIf { it.isNotBlank() } ?: periodTitle(s, e)) to page.period.subtitle
                        }
                        else -> stringResource(R.string.long_break_title) to stringResource(R.string.long_break_range_short)
                    }
                    Text(title, style = TempoType.label, color = c.text, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub.isNotBlank()) Text(sub, style = TempoType.caption, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                NavArrow(TempoIcons.ChevronRight, stringResource(R.string.next_period), enabled = pageIdx < all.lastIndex) { forward = true; pageIdx++; week = 0 }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page is Page.Of) {
                    TempoButton(stringResource(R.string.edit_period), { editPeriod = page.period.id }, Modifier.weight(1f), kind = ButtonKind.Soft, icon = TempoIcons.Edit, height = 40.dp)
                }
                TempoButton(stringResource(R.string.add_period), { addPeriod = true }, Modifier.weight(1f), kind = ButtonKind.Outline, icon = TempoIcons.Plus, height = 40.dp)
            }
        } else {
            Text(stringResource(R.string.weekly_program_sub), style = TempoType.body, color = c.text2)
            TempoButton(stringResource(R.string.add_period), { addPeriod = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = TempoIcons.Plus, height = 40.dp)
        }

        AnimatedContent(
            page,
            transitionSpec = {
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 * dir } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 4 * dir } + fadeOut(tween(160)))
            },
            label = "page",
        ) { p ->
            when (p) {
                Page.LongBreak -> LongBreakCard(state)
                Page.Weekly, is Page.Of -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val period = (p as? Page.Of)?.period
                    if (period != null) {
                        Segmented(listOf(0, 1, 2, 3), week, { week = it }, { stringResource(R.string.week_n, it + 1) })
                        val (ws, we) = weekRange(state, period, week)
                        Text(stringResource(R.string.week_dates, dateShort(ws), dateShort(we)), style = TempoType.caption, color = c.text2)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.entries.forEach { d ->
                            val sel = d.value == day
                            val isToday = state.today.dayOfWeek == d &&
                                (period == null || (todayPeriod == period && schedule.weekIndex(period, state.today) == week))
                            Pressable(
                                onClick = { day = d.value },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = if (sel) c.inverse else c.card,
                                border = BorderStroke(1.dp, if (sel) c.inverse else c.line),
                                overlay = if (sel) c.onInverse else c.text,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(dayShort(d), style = TempoType.label.copy(fontSize = TempoType.caption.fontSize * 1.08), color = if (sel) c.onInverse else c.text, maxLines = 1)
                                    if (isToday) Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (sel) c.onInverse else c.accent))
                                }
                            }
                        }
                    }
                    val concrete = period?.let { firstDateOf(state, it, week, DayOfWeek.of(day)) }
                    val br = concrete?.let { schedule.breakOn(it) }
                    if (br != null) {
                        Text(stringResource(R.string.day_in_break, br.name), style = TempoType.caption, color = c.warnIcon)
                    } else if (concrete != null && !concrete.isBefore(state.today)) {
                        TempoButton(stringResource(R.string.make_day_break, dateShort(concrete)), { onOpenBreaks(concrete) }, kind = ButtonKind.Ghost, icon = TempoIcons.Plane, height = 36.dp)
                    }
                    if (!wide) {
                        AnimatedContent(Triple(period?.id, week, day), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "day") { (_, w, d) ->
                            DayBlocks(state, actions, period, w, DayOfWeek.of(d)) { editing = it }
                        }
                    }
                }
            }
        }
    }, right = {
        if (wide && page != Page.LongBreak) {
            val period = (page as? Page.Of)?.period
            val date = period?.let { firstDateOf(state, it, week, DayOfWeek.of(day)) }
            Text(
                date?.let { dev.ihtiyar.tempo.ui.dateLong(it) } ?: dayShort(DayOfWeek.of(day)),
                Modifier.padding(top = 6.dp, bottom = 2.dp), style = TempoType.section, color = c.text,
            )
            AnimatedContent(Triple(period?.id, week, day), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "dayWide") { (_, w, d) ->
                DayBlocks(state, actions, period, w, DayOfWeek.of(d)) { editing = it }
            }
        }
    })

    editPeriod?.let { id -> PeriodSheet(state, actions, schedule.effById(id)) { editPeriod = null } }
    if (addPeriod) PeriodSheet(state, actions, null) { addPeriod = false }

    when (val e = editing) {
        is EditTarget.Preset -> PresetBlockDialog(state, actions, e) { editing = null }
        is EditTarget.Custom -> CustomBlockDialog(state, actions, e) { editing = null }
        null -> Unit
    }
}

@Composable
private fun DayBlocks(state: AppState, actions: AppActions, period: Period?, week: Int, day: DayOfWeek, onEdit: (EditTarget) -> Unit) {
    val c = Tempo.colors
    val schedule = state.schedule
    val date = if (period != null) firstDateOf(state, period, week, day) else state.today
    val blocks = if (period != null) schedule.blocksFor(period, day, week, date, includeHidden = true) else schedule.weeklyBlocks(day, date)
    val shownSlots = blocks.filter { it.customId == null }.map { it.slotIndex }.toSet()
    val freeSlots = period?.slots?.indices?.filter { it !in shownSlots }.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (blocks.isEmpty() && freeSlots.isEmpty()) {
            Text(stringResource(R.string.no_blocks_day), style = TempoType.body, color = c.text2)
        }
        blocks.forEach { b ->
            val muted = b.subject in state.settings.mutedSubjects || !state.settings.alarmsEnabled
            BlockCard(
                time = "${b.start.hm()} – ${b.end.hm()} · ${subjectLabel(b.subject)}",
                title = b.topic,
                extra = state.makeups.plannedFor(b).map { stringResource(R.string.makeup_prefix, it.source.topic) },
                color = subjectColor(b.subject),
                badge = when {
                    b.hidden -> stringResource(R.string.hidden)
                    b.customId != null -> stringResource(R.string.mine)
                    else -> null
                },
                dim = b.hidden,
                onClick = {
                    onEdit(
                        if (b.customId != null) EditTarget.Custom(schedule.custom.blocks.firstOrNull { it.id == b.customId }, day, period?.id)
                        else EditTarget.Preset(period!!, day, week, b.slotIndex, b),
                    )
                },
            ) {
                if (!b.hidden) {
                    Pressable(
                        onClick = { actions.setSubjectMuted(b.subject, b.subject !in state.settings.mutedSubjects) },
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (muted) c.lineSoft else c.accentSoft,
                        contentDescription = stringResource(R.string.toggle_block_alarm),
                        pressScale = 0.9f,
                    ) {
                        Icon(if (muted) TempoIcons.BellOff else TempoIcons.Bell, null, Modifier.size(18.dp), tint = if (muted) c.muted else c.accent)
                    }
                }
            }
        }
        freeSlots.forEach { i ->
            val (st, en) = schedule.slotTime(period!!, i)
            BlockCard(
                time = "${st.hm()} – ${en.hm()} · ${subjectLabel(period.slots[i].subject)}",
                title = stringResource(R.string.free_tap_to_fill),
                color = c.switchOff,
                badge = null,
                dim = true,
                onClick = { onEdit(EditTarget.Preset(period, day, week, i, null)) },
            ) {}
        }
        TempoButton(
            stringResource(R.string.add_block), { onEdit(EditTarget.Custom(null, day, period?.id)) },
            Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 48.dp,
        )
    }
}

@Composable
private fun BlockCard(
    time: String,
    title: String,
    color: androidx.compose.ui.graphics.Color,
    badge: String?,
    dim: Boolean,
    onClick: () -> Unit,
    extra: List<String> = emptyList(),
    trailing: @Composable () -> Unit,
) {
    val c = Tempo.colors
    Pressable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.line),
        pressScale = 0.98f,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp)
                .alpha(if (dim) 0.6f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorBar(color, 38.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(time, Modifier.weight(1f, fill = false), style = TempoType.caption, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (badge != null) {
                        Text(
                            badge, Modifier.clip(CircleShape).background(c.lineSoft).padding(horizontal = 8.dp, vertical = 1.dp),
                            style = TempoType.caption, color = c.text2,
                        )
                    }
                }
                Text(title, style = TempoType.bodyStrong, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                extra.forEach { Text("+ $it", style = TempoType.caption, color = c.warnIcon, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            trailing()
        }
    }
}

@Composable
private fun SubjectChips(state: AppState, selected: String, onSelect: (String) -> Unit) {
    dev.ihtiyar.tempo.ui.components.ChipFlow {
        state.schedule.scheduleSubjects.forEach { s ->
            Pill(subjectLabel(s), s == selected, { onSelect(s) }, height = 36.dp, selectedColor = subjectColor(s))
        }
    }
}

/** Topic field with a "pick from tick list" helper underneath. */
@Composable
private fun TopicInput(state: AppState, subject: String, topic: String, topicId: String?, onChange: (String, String?) -> Unit) {
    val c = Tempo.colors
    var picking by remember { mutableStateOf(false) }
    TempoTextField(topic, { onChange(it.take(80), null) }, stringResource(R.string.topic_label), placeholder = stringResource(R.string.topic_placeholder))
    if (topicId != null) {
        Text(stringResource(R.string.linked_topic_note), style = TempoType.caption, color = c.success)
    }
    val available = state.schedule.allTopics(subject)
    if (available.isNotEmpty()) {
        TempoButton(stringResource(R.string.pick_from_topics), { picking = !picking }, kind = ButtonKind.Ghost, icon = TempoIcons.ListIcon, height = 36.dp)
        androidx.compose.animation.AnimatedVisibility(picking) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.bg)
                    .verticalScroll(rememberScrollState()),
            ) {
                state.schedule.categoriesOf(subject).forEach { cat ->
                    val items = state.schedule.topicsIn(cat.id)
                    if (items.isEmpty()) return@forEach
                    if (cat.title.isNotBlank()) {
                        Text(cat.title.uppercase(), Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp), style = TempoType.overline, color = c.text2)
                    }
                    items.forEach { t ->
                        Pressable({ onChange(t.name, t.id); picking = false }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp), pressScale = 1f) {
                            Text(t.name, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), style = TempoType.bodyStrong, color = c.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetBlockDialog(state: AppState, actions: AppActions, t: EditTarget.Preset, onDone: () -> Unit) {
    val c = Tempo.colors
    val schedule = state.schedule
    val baseSlot = t.period.slots[t.slot]
    var topic by remember { mutableStateOf(t.block?.topic.orEmpty()) }
    var topicId by remember { mutableStateOf(t.block?.topicId) }
    var subject by remember { mutableStateOf(t.block?.subject ?: baseSlot.subject) }
    var allWeeks by remember { mutableStateOf(false) }
    val (s0, e0) = schedule.slotTime(t.period, t.slot)
    var start by remember { mutableStateOf(s0) }
    var end by remember { mutableStateOf(e0) }
    var confirmReset by remember { mutableStateOf(false) }
    val hidden = t.block?.hidden == true
    val hasEdits = (0..3).any { schedule.edit(t.period, t.day, t.slot, it) != null } ||
        schedule.edit(t.period, t.day, t.slot, -1) != null || schedule.hasTimeOverride(t.period, t.slot)
    val valid = topic.isNotBlank() && end.isAfter(start)

    TempoSheet(
        title = if (t.block == null) stringResource(R.string.fill_slot) else stringResource(R.string.edit_block),
        subtitle = "${dayLong(t.day)} · ${stringResource(R.string.week_n, t.week + 1)}",
        onDismiss = onDone,
        saveEnabled = valid,
        onSave = {
            val w = if (allWeeks) -1 else t.week
            if (topic != t.block?.topic || subject != t.block?.subject || hidden || topicId != t.block?.topicId) {
                actions.editCell(t.period.id, t.day.value, t.slot, w, topic, subject.takeIf { it != baseSlot.subject }, topicId = topicId)
            }
            if (start != s0 || end != e0) actions.setSlotTime(t.period.id, t.slot, start.hm(), end.hm())
            onDone()
        },
        destructiveLabel = if (t.block != null && !hidden) stringResource(R.string.hide_block) else null,
        confirmTitle = stringResource(R.string.hide_block_q),
        confirmText = stringResource(if (allWeeks) R.string.hide_block_all_text else R.string.hide_block_week_text),
        onDestructive = {
            actions.editCell(t.period.id, t.day.value, t.slot, if (allWeeks) -1 else t.week, null, null, hidden = true)
            onDone()
        },
    ) {
        Text(stringResource(R.string.subject), style = TempoType.caption, color = c.text2)
        SubjectChips(state, subject) { subject = it }
        TopicInput(state, subject, topic, topicId) { name, id -> topic = name; topicId = id }
        Text(stringResource(R.string.apply_to), style = TempoType.caption, color = c.text2)
        Segmented(listOf(false, true), allWeeks, { allWeeks = it }, {
            if (it) stringResource(R.string.all_weeks) else stringResource(R.string.this_week_only)
        }, height = 36.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeField(stringResource(R.string.start_time), start, { start = it }, Modifier.weight(1f))
            TimeField(stringResource(R.string.end_time), end, { end = it }, Modifier.weight(1f))
        }
        if (!end.isAfter(start)) Text(stringResource(R.string.end_after_start), style = TempoType.caption, color = c.danger)
        Text(stringResource(R.string.time_change_note), style = TempoType.caption, color = c.text2)
        if (hasEdits || hidden) {
            TempoButton(stringResource(R.string.reset_to_plan), { confirmReset = true }, kind = ButtonKind.Outline, height = 40.dp)
        }
    }
    if (confirmReset) {
        dev.ihtiyar.tempo.ui.components.TempoDialog(
            title = stringResource(R.string.reset_to_plan),
            subtitle = stringResource(R.string.reset_block_text),
            onDismiss = { confirmReset = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmReset = false }, kind = ButtonKind.Ghost) },
            confirm = {
                TempoButton(stringResource(R.string.reset_to_plan), {
                    actions.resetCell(t.period.id, t.day.value, t.slot)
                    actions.setSlotTime(t.period.id, t.slot, null, null)
                    confirmReset = false
                    onDone()
                })
            },
        )
    }
}

@Composable
private fun CustomBlockDialog(state: AppState, actions: AppActions, t: EditTarget.Custom, onDone: () -> Unit) {
    val c = Tempo.colors
    val b = t.block
    val subjects = state.schedule.scheduleSubjects
    var subject by remember { mutableStateOf(b?.subject ?: subjects.firstOrNull().orEmpty()) }
    var topic by remember { mutableStateOf(b?.topic.orEmpty()) }
    var topicId by remember { mutableStateOf(b?.topicId) }
    var start by remember { mutableStateOf(b?.start?.let(LocalTime::parse) ?: LocalTime.of(18, 0)) }
    var end by remember { mutableStateOf(b?.end?.let(LocalTime::parse) ?: LocalTime.of(19, 0)) }
    var days by remember { mutableStateOf(b?.days ?: dayBit(t.day)) }
    var everyWeek by remember { mutableStateOf(b?.periodId == null && (b != null || t.periodId == null)) }
    val valid = subject in subjects && topic.isNotBlank() && end.isAfter(start) && days != 0

    TempoSheet(
        title = if (b == null) stringResource(R.string.add_block) else stringResource(R.string.edit_block),
        onDismiss = onDone,
        saveEnabled = valid,
        onSave = {
            actions.saveBlock(
                CustomBlock(
                    id = b?.id ?: 0, subject = subject, topic = topic.trim(), days = days,
                    start = start.hm(), end = end.hm(), periodId = if (everyWeek) null else t.periodId,
                    topicId = topicId,
                ),
            )
            onDone()
        },
        destructiveLabel = if (b != null) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_block_q),
        onDestructive = b?.let { { actions.deleteBlock(it.id); onDone() } },
    ) {
        if (subjects.isEmpty()) {
            Text(stringResource(R.string.add_subject_first), style = TempoType.body, color = c.danger)
        }
        Text(stringResource(R.string.subject), style = TempoType.caption, color = c.text2)
        SubjectChips(state, subject) { subject = it }
        TopicInput(state, subject, topic, topicId) { name, id -> topic = name; topicId = id }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeField(stringResource(R.string.start_time), start, { start = it }, Modifier.weight(1f))
            TimeField(stringResource(R.string.end_time), end, { end = it }, Modifier.weight(1f))
        }
        if (!end.isAfter(start)) Text(stringResource(R.string.end_after_start), style = TempoType.caption, color = c.danger)
        Text(stringResource(R.string.days), style = TempoType.caption, color = c.text2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.forEach { d ->
                val on = days and dayBit(d) != 0
                Pill(dayShort(d), on, { days = days xor dayBit(d) }, Modifier.weight(1f), height = 40.dp, shape = RoundedCornerShape(12.dp))
            }
        }
        if (t.periodId != null) {
            Text(stringResource(R.string.repeat), style = TempoType.caption, color = c.text2)
            Segmented(listOf(false, true), everyWeek, { everyWeek = it }, {
                if (it) stringResource(R.string.every_week) else stringResource(R.string.this_period_only)
            }, height = 36.dp)
        }
    }
}

@Composable
private fun dayLong(d: DayOfWeek): String =
    d.getDisplayName(java.time.format.TextStyle.FULL, dev.ihtiyar.tempo.ui.appLocale()).replaceFirstChar { it.titlecase() }

private fun firstDateOf(state: AppState, p: Period, week: Int, day: DayOfWeek): LocalDate {
    val (s, e) = state.schedule.range(p)
    var d = s
    while (!d.isAfter(e)) {
        if (d.dayOfWeek == day && state.schedule.weekOf(p, d) == week) return d
        d = d.plusDays(1)
    }
    return s
}

private fun weekRange(state: AppState, p: Period, week: Int): Pair<LocalDate, LocalDate> {
    val (s, e) = state.schedule.range(p)
    var first: LocalDate? = null
    var last: LocalDate? = null
    var d = s
    while (!d.isAfter(e)) {
        if (state.schedule.weekOf(p, d) == week) {
            if (first == null) first = d
            last = d
        }
        d = d.plusDays(1)
    }
    return (first ?: s) to (last ?: e)
}

@Composable
private fun NavArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, cd: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Tempo.colors
    Pressable(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp), shape = RoundedCornerShape(12.dp), contentDescription = cd, pressScale = 0.9f) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) c.text else c.switchOff)
    }
}

@Suppress("NOTHING_TO_INLINE")
internal inline fun mutableIntStateOfCompat(v: Int) = androidx.compose.runtime.mutableIntStateOf(v)
