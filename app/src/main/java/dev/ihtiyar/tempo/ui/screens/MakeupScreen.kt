package dev.ihtiyar.tempo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.plan.MakeupItem
import dev.ihtiyar.tempo.data.plan.MakeupReason
import dev.ihtiyar.tempo.data.plan.MakeupState
import dev.ihtiyar.tempo.data.plan.Makeups
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.RangeCalendar
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.Segmented
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoCheckbox
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TimeField
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.dayShort
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private enum class MkTab { PENDING, PLANNED, SKIPPED }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MakeupScreen(state: AppState, actions: AppActions, onBack: () -> Unit) {
    val c = Tempo.colors
    val data = state.makeups
    var tab by remember { mutableStateOf(MkTab.PENDING) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var selecting by remember { mutableStateOf(false) }
    var planFor by remember { mutableStateOf<List<MakeupItem>?>(null) }
    var showBreakSkips by remember { mutableStateOf(false) }
    val list = when (tab) {
        MkTab.PENDING -> data.pending
        MkTab.PLANNED -> data.planned
        MkTab.SKIPPED -> data.skipped
    }
    val visibleKeys = list.map { it.key }.toSet()
    val sel = selected intersect visibleKeys
    fun exitSelection() { selecting = false; selected = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.inverse)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pressable(::exitSelection, Modifier.size(44.dp), shape = CircleShape, overlay = c.onInverse, contentDescription = stringResource(R.string.close)) {
                        Icon(TempoIcons.Close, null, Modifier.size(22.dp), tint = c.onInverse)
                    }
                    Text(stringResource(R.string.n_selected, sel.size), Modifier.weight(1f), style = TempoType.heading.copy(fontSize = TempoType.bodyStrong.fontSize * 1.1), color = c.onInverse)
                    val all = sel.size == visibleKeys.size && visibleKeys.isNotEmpty()
                    Pressable({ selected = if (all) emptySet() else visibleKeys }, shape = RoundedCornerShape(10.dp), overlay = c.onInverse) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TriCheck(all, sel.isNotEmpty() && !all, c.accent)
                            Text(stringResource(R.string.select_all), style = TempoType.label, color = c.onInverse)
                        }
                    }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (selecting) 110.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!selecting) BackHeader(stringResource(R.string.makeup_title), onBack)
                Segmented(MkTab.entries.toList(), tab, { tab = it; exitSelection() }, {
                    when (it) {
                        MkTab.PENDING -> stringResource(R.string.tab_pending, data.pending.size)
                        MkTab.PLANNED -> stringResource(R.string.tab_planned, data.planned.size)
                        MkTab.SKIPPED -> stringResource(R.string.tab_skipped)
                    }
                })
                if (tab == MkTab.PENDING && list.isNotEmpty() && !selecting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TempoButton(stringResource(R.string.plan_all_next), { actions.planMakeupsNext(visibleKeys) }, Modifier.weight(1f), kind = ButtonKind.Soft, height = 40.dp)
                        TempoButton(stringResource(R.string.select), { selecting = true }, kind = ButtonKind.Outline, height = 40.dp)
                    }
                }
                if (list.isEmpty()) {
                    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                        Text(
                            stringResource(
                                when (tab) {
                                    MkTab.PENDING -> R.string.makeup_empty_pending
                                    MkTab.PLANNED -> R.string.makeup_empty_planned
                                    MkTab.SKIPPED -> R.string.makeup_empty_skipped
                                },
                            ),
                            style = TempoType.body, color = c.text2,
                        )
                    }
                } else {
                    SectionLabel(
                        when (tab) {
                            MkTab.PENDING -> stringResource(R.string.waiting_oldest_first)
                            MkTab.PLANNED -> stringResource(R.string.planned_upcoming)
                            MkTab.SKIPPED -> stringResource(R.string.skipped_list)
                        },
                    )
                    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        list.forEachIndexed { i, item ->
                            if (i > 0) Divider()
                            MakeupRow(
                                state, item, selecting, item.key in sel,
                                onClick = {
                                    if (selecting) selected = if (item.key in sel) sel - item.key else sel + item.key
                                    else planFor = listOf(item)
                                },
                                onLongClick = { selecting = true; selected = sel + item.key },
                            )
                        }
                    }
                }
                if (tab == MkTab.SKIPPED && data.skippedBreaks.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.skipped_by_breaks))
                    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                        data.skippedBreaks.forEachIndexed { i, b ->
                            if (i > 0) Divider()
                            dev.ihtiyar.tempo.ui.components.SettingRow(
                                b.name, "${dateShort(b.start)} – ${dateShort(b.end)} · " + stringResource(R.string.n_topics_skipped, b.topics),
                                leading = { Icon(TempoIcons.Plane, null, Modifier.size(20.dp), tint = c.text2) },
                            )
                        }
                    }
                    Text(stringResource(R.string.skipped_by_breaks_hint), style = TempoType.caption, color = c.text2)
                }
                if (showBreakSkips) Unit
            }
        }

        AnimatedVisibility(
            selecting,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.card)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val keys = sel.toList()
                val enabled = keys.isNotEmpty()
                if (tab == MkTab.SKIPPED) {
                    TempoButton(stringResource(R.string.restore_to_list), { actions.setMakeupState(keys, "PENDING"); exitSelection() }, Modifier.weight(1f), enabled = enabled, height = 48.dp)
                } else {
                    TempoButton(stringResource(R.string.skip), { actions.setMakeupState(keys, "SKIPPED"); exitSelection() }, Modifier.weight(1f), kind = ButtonKind.Danger, enabled = enabled, height = 48.dp)
                    TempoButton(stringResource(R.string.already_done), { actions.setMakeupState(keys, "DONE"); exitSelection() }, Modifier.weight(1f), kind = ButtonKind.Outline, enabled = enabled, height = 48.dp)
                    TempoButton(
                        stringResource(R.string.plan_n, keys.size),
                        { planFor = list.filter { it.key in sel } },
                        Modifier.weight(1.3f), enabled = enabled, height = 48.dp,
                    )
                }
            }
        }
    }

    planFor?.let { items -> PlanSheet(state, actions, items) { planFor = null; exitSelection() } }
}

@Composable
private fun TriCheck(all: Boolean, partial: Boolean, color: Color) {
    if (partial) {
        Box(Modifier.size(22.dp).background(color, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 10.dp, height = 2.5.dp).background(Color.White))
        }
    } else {
        TempoCheckbox(all, color)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MakeupRow(state: AppState, item: MakeupItem, selecting: Boolean, checked: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = Tempo.colors
    val b = item.source
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = ripple(),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) TempoCheckbox(checked, c.accent) else ColorBar(subjectColor(b.subject), 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b.topic, style = TempoType.bodyStrong, color = c.text)
            Text("${subjectLabel(b.subject)} · ${dateShort(b.date)} ${dayShort(b.date.dayOfWeek)} · ${b.start.hm()}", style = TempoType.caption, color = c.text2)
            ChipFlow {
                val age = ChronoUnit.DAYS.between(b.date, state.today)
                if (item.state == MakeupState.PENDING && age >= 7) Tag(stringResource(R.string.days_ago, age.toInt()), c.danger.copy(alpha = 0.12f), c.danger)
                when (item.reason) {
                    MakeupReason.MISSED -> Tag(stringResource(R.string.reason_missed))
                    MakeupReason.SKIPPED -> Tag(stringResource(R.string.reason_skipped))
                    MakeupReason.BREAK -> Tag(stringResource(R.string.reason_break, item.breakName.orEmpty()))
                }
                if (item.missedCount > 0) Tag(stringResource(R.string.missed_again, item.missedCount + 1), c.warnBg, c.warnIcon)
                if (item.state == MakeupState.AUTO) Tag(stringResource(R.string.auto_skipped))
                if (item.state == MakeupState.PLANNED && item.targetDate != null) {
                    val target = state.schedule.blocksOn(item.targetDate).firstOrNull { it.slotIndex == item.targetSlot }
                    Tag("→ ${dateShort(item.targetDate)} ${target?.start?.hm().orEmpty()} ${target?.let { subjectLabel(it.subject) }.orEmpty()}", c.accentSoft, c.accent)
                }
            }
        }
        if (!selecting) Icon(TempoIcons.ChevronRight, null, Modifier.padding(top = 10.dp).size(18.dp), tint = c.muted)
    }
}

@Composable
private fun Tag(text: String, bg: Color = Tempo.colors.lineSoft, fg: Color = Tempo.colors.text2) {
    Text(
        text,
        Modifier
            .background(bg, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = TempoType.caption, color = fg, maxLines = 1, softWrap = false,
    )
}

/** Where should the selected topic(s) be made up? Options expand only when chosen. */
@Composable
fun PlanSheet(state: AppState, actions: AppActions, items: List<MakeupItem>, onDone: () -> Unit) {
    val c = Tempo.colors
    val s = state.settings
    val keys = items.map { it.key }
    val single = items.singleOrNull()
    val subjects = items.map { it.source.subject }.distinct()
    var option by remember { mutableStateOf("NEXT") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var slot by remember { mutableStateOf<Int?>(null) }
    var newBlock by remember { mutableStateOf(false) }
    var nbStart by remember { mutableStateOf(LocalTime.of(18, 0)) }
    var nbEnd by remember { mutableStateOf(LocalTime.of(19, 0)) }
    var nbSubject by remember { mutableStateOf(subjects.first()) }

    val now = state.now
    val taken = state.makeups.planned.mapNotNull { it.targetKey }.toSet()
    val next = single?.let { Makeups.nextSlotFor(state.schedule, it.source.subject, maxOf(now, it.source.endAt), taken) }
    val dayValid = day?.let { !it.isBefore(state.today) && state.schedule.breakOn(it) == null } ?: false
    val canSave = when (option) {
        "NEXT" -> single == null || next != null
        "MAKEUP_DAY" -> true
        else -> dayValid && (if (newBlock) nbEnd.isAfter(nbStart) else slot != null)
    }

    TempoSheet(
        title = single?.source?.topic ?: stringResource(R.string.plan_n_topics, items.size),
        subtitle = single?.let { "${subjectLabel(it.source.subject)} · " + stringResource(R.string.left_from, dateMedium(it.source.date)) }
            ?: subjects.map { subjectLabel(it) }.joinToString(" · "),
        onDismiss = onDone,
        saveLabel = stringResource(R.string.plan),
        saveEnabled = canSave,
        onSave = {
            when (option) {
                "NEXT" -> actions.planMakeupsNext(keys)
                "MAKEUP_DAY" -> actions.planMakeupsOnMakeupDay(keys)
                else -> {
                    val d = day!!
                    if (newBlock) actions.planMakeupsNewBlock(keys, d, nbSubject, nbStart.hm(), nbEnd.hm())
                    else actions.planMakeupsAt(keys, d, slot!!)
                }
            }
            onDone()
        },
        destructiveLabel = stringResource(R.string.skip),
        confirmTitle = stringResource(R.string.skip_q, items.size),
        confirmText = stringResource(R.string.skip_text),
        onDestructive = { actions.setMakeupState(keys, "SKIPPED"); onDone() },
    ) {
        SectionLabel(stringResource(R.string.where_to_plan))
        RadioCard(
            option == "NEXT",
            if (single != null) stringResource(R.string.next_subject_block, subjectLabel(single.source.subject)) else stringResource(R.string.next_blocks_each),
            when {
                single == null -> stringResource(R.string.next_blocks_each_sub)
                next == null -> stringResource(R.string.no_next_block)
                else -> "${dateShort(next.date)} ${dayShort(next.date.dayOfWeek)} · ${next.start.hm()}–${next.end.hm()} · " + stringResource(R.string.together_with, next.topic)
            },
        ) { option = "NEXT" }
        if (s.makeupDayEnabled) {
            RadioCard(
                option == "MAKEUP_DAY", stringResource(R.string.makeup_day),
                "${dayShort(java.time.DayOfWeek.of(s.makeupDay))} · ${s.makeupStart}–${s.makeupEnd}",
            ) { option = "MAKEUP_DAY" }
        }
        RadioCard(
            option == "OTHER", stringResource(R.string.other_day), stringResource(R.string.other_day_sub),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RangeCalendar(day, null, onPick = { day = it; slot = null })
                    val d = day
                    when {
                        d == null -> Unit
                        d.isBefore(state.today) -> Text(stringResource(R.string.pick_future_day), style = TempoType.caption, color = c.danger)
                        state.schedule.breakOn(d) != null -> Text(stringResource(R.string.day_is_break), style = TempoType.caption, color = c.danger)
                        else -> {
                            Text(stringResource(R.string.pick_block_on, dateMedium(d)), style = TempoType.caption, color = c.text2)
                            ChipFlow {
                                state.schedule.blocksOn(d).forEach { blk ->
                                    Pill("${subjectLabel(blk.subject)} ${blk.start.hm()}", !newBlock && slot == blk.slotIndex, { slot = blk.slotIndex; newBlock = false }, height = 36.dp, selectedColor = subjectColor(blk.subject))
                                }
                                Pill("＋ " + stringResource(R.string.new_block), newBlock, { newBlock = true; slot = null }, height = 36.dp)
                            }
                            if (newBlock) {
                                if (subjects.size > 1 || state.schedule.scheduleSubjects.size > 1) {
                                    ChipFlow {
                                        state.schedule.scheduleSubjects.forEach { id ->
                                            Pill(subjectLabel(id), nbSubject == id, { nbSubject = id }, height = 34.dp, selectedColor = subjectColor(id))
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TimeField(stringResource(R.string.start_time), nbStart, { nbStart = it }, Modifier.weight(1f))
                                    TimeField(stringResource(R.string.end_time), nbEnd, { nbEnd = it }, Modifier.weight(1f))
                                }
                                if (!nbEnd.isAfter(nbStart)) Text(stringResource(R.string.end_after_start), style = TempoType.caption, color = c.danger)
                            }
                        }
                    }
                }
            },
        ) { option = "OTHER" }
        if (items.any { it.state == MakeupState.PLANNED }) {
            TempoButton(stringResource(R.string.unplan), { actions.setMakeupState(keys, "PENDING"); onDone() }, kind = ButtonKind.Ghost, height = 40.dp)
        }
        TempoButton(stringResource(R.string.already_done), { actions.setMakeupState(keys, "DONE"); onDone() }, kind = ButtonKind.Outline, height = 40.dp)
    }
}
