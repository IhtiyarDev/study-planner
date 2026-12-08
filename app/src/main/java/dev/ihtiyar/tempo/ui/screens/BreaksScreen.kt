package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.BreakPeriod
import dev.ihtiyar.tempo.data.plan.MakeupReason
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.RangeCalendar
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.SettingRow
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoSwitch
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

val BREAK_MODES = listOf("MAKEUP", "SHIFT", "SKIP")

@Composable
fun modeLabel(mode: String) = stringResource(
    when (mode) {
        "SHIFT" -> R.string.mode_shift
        "SKIP" -> R.string.mode_skip
        else -> R.string.mode_makeup
    },
)

@Composable
fun BreaksScreen(state: AppState, actions: AppActions, onBack: () -> Unit, prefillDate: LocalDate? = null) {
    val c = Tempo.colors
    val breaks = state.schedule.custom.breaks
    var editing by remember { mutableStateOf<BreakPeriod?>(null) }
    var adding by remember { mutableStateOf(prefillDate != null) }
    val today = state.today
    val (past, upcoming) = breaks.partition { !it.yearly && LocalDate.parse(it.end).isBefore(today) }

    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.breaks), onBack)
        Text(stringResource(R.string.breaks_intro), style = TempoType.body, color = c.text2)
        TempoButton(stringResource(R.string.add_break), { adding = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = TempoIcons.Plus, height = 48.dp)

        if (breaks.isEmpty()) {
            Text(stringResource(R.string.no_breaks), style = TempoType.body, color = c.text2)
        }
        if (upcoming.isNotEmpty()) {
            SectionLabel(stringResource(R.string.upcoming_current))
            BreakList(state, upcoming) { editing = it }
        }
        if (past.isNotEmpty()) {
            SectionLabel(stringResource(R.string.past))
            BreakList(state, past.reversed()) { editing = it }
        }
        Text(stringResource(R.string.breaks_tip), style = TempoType.caption, color = c.text2)
    }

    editing?.let { b -> BreakSheet(state, actions, b, null) { editing = null } }
    if (adding) BreakSheet(state, actions, null, prefillDate ?: today) { adding = false }
}

@Composable
private fun BreakList(state: AppState, list: List<BreakPeriod>, onOpen: (BreakPeriod) -> Unit) {
    val c = Tempo.colors
    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        list.forEachIndexed { i, b ->
            if (i > 0) Divider()
            val st = LocalDate.parse(b.start)
            val en = LocalDate.parse(b.end)
            val days = ChronoUnit.DAYS.between(st, en) + 1
            val waiting = state.makeups.pending.count { it.reason == MakeupReason.BREAK && it.breakName == b.name }
            val range = if (st == en) dateMedium(st) else "${dateShort(st)} – ${dateMedium(en)}"
            val extra = buildString {
                append(range)
                if (b.yearly) append(" · ").append(stringResource(R.string.every_year))
                append(" · ").append(modeLabel(if (b.yearly) "SKIP" else b.mode))
            }
            SettingRow(b.name, extra, onClick = { onOpen(b) }, leading = { Icon(TempoIcons.Plane, null, Modifier.size(20.dp), tint = c.accent) }) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.days_n, days.toInt()), style = TempoType.caption, color = c.text2)
                    if (waiting > 0) Text(stringResource(R.string.n_waiting, waiting), style = TempoType.caption, color = c.warnIcon)
                }
            }
        }
    }
}

/** Create or edit a break. After creating a "make up" break, asks what to do with its topics. */
@Composable
fun BreakSheet(state: AppState, actions: AppActions, existing: BreakPeriod?, prefill: LocalDate?, onDone: () -> Unit) {
    val c = Tempo.colors
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var start by remember { mutableStateOf<LocalDate?>(existing?.start?.let(LocalDate::parse) ?: prefill) }
    var end by remember { mutableStateOf<LocalDate?>(existing?.end?.let(LocalDate::parse) ?: prefill) }
    var yearly by remember { mutableStateOf(existing?.yearly ?: false) }
    var mode by remember { mutableStateOf(existing?.mode ?: "MAKEUP") }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var askTopics by remember { mutableStateOf<BreakPeriod?>(null) }

    val valid = name.isNotBlank() && start != null
    val pending = askTopics
    if (pending != null) {
        BreakTopicsSheet(state, pending, actions, onDone)
        return
    }
    TempoSheet(
        title = if (existing == null) stringResource(R.string.add_break) else stringResource(R.string.edit_break),
        onDismiss = onDone,
        saveEnabled = valid,
        onSave = {
            val s = start!!
            val e = (end ?: s).let { if (it.isBefore(s)) s else it }
            val b = BreakPeriod(existing?.id ?: 0, name.trim(), s.toString(), e.toString(), if (yearly) "SKIP" else mode, yearly, note.trim())
            val underlying = generateSequence(s) { it.plusDays(1) }.takeWhile { !it.isAfter(e) }
                .sumOf { state.schedule.underlyingBlocks(it).size }
            if (existing == null && b.mode == "MAKEUP" && underlying > 0) {
                actions.saveBreak(b)
                askTopics = b
            } else {
                actions.saveBreak(b)
                onDone()
            }
        },
        destructiveLabel = if (existing != null) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_break_q, existing?.name.orEmpty()),
        confirmText = stringResource(R.string.delete_break_text),
        onDestructive = existing?.let { { actions.deleteBreak(it.id); onDone() } },
    ) {
        TempoTextField(name, { name = it.take(40) }, stringResource(R.string.break_name), placeholder = stringResource(R.string.break_name_hint))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateBox(stringResource(R.string.start_date), start, Modifier.weight(1f))
            DateBox(stringResource(R.string.end_date), end, Modifier.weight(1f))
        }
        Text(stringResource(R.string.break_pick_help), style = TempoType.caption, color = c.text2)
        RangeCalendar(start, end, onPick = { d ->
            val s = start
            when {
                s == null || (end != null && end != s) -> { start = d; end = d }
                d.isBefore(s) -> { start = d; end = s }
                else -> end = d
            }
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.every_year), style = TempoType.bodyStrong, color = c.text)
                Text(stringResource(R.string.every_year_sub), style = TempoType.caption, color = c.text2)
            }
            TempoSwitch(yearly, { yearly = it }, stringResource(R.string.every_year))
        }
        if (!yearly) {
            Text(stringResource(R.string.break_topics_q), style = TempoType.caption, color = c.text2)
            BREAK_MODES.forEach { m ->
                RadioCard(
                    selected = mode == m,
                    title = modeLabel(m),
                    text = stringResource(
                        when (m) {
                            "SHIFT" -> R.string.mode_shift_sub
                            "SKIP" -> R.string.mode_skip_sub
                            else -> R.string.mode_makeup_sub
                        },
                    ),
                ) { mode = m }
            }
        }
        TempoTextField(note, { note = it.take(120) }, stringResource(R.string.note_label), placeholder = stringResource(R.string.optional))
    }
}

/** Asked once right after a break is created: what to do with the topics it covers. */
@Composable
private fun BreakTopicsSheet(state: AppState, b: BreakPeriod, actions: AppActions, onDone: () -> Unit) {
    val st = LocalDate.parse(b.start)
    val en = LocalDate.parse(b.end)
    val blocks = generateSequence(st) { it.plusDays(1) }.takeWhile { !it.isAfter(en) }.flatMap { state.schedule.underlyingBlocks(it) }.toList()
    val repeating = blocks.count { state.schedule.isRepetitive(it) }
    val count = blocks.size - repeating
    var choice by remember { mutableStateOf("NEXT") }
    TempoSheet(
        title = stringResource(R.string.break_topics_title, count),
        subtitle = "${b.name} · ${dateShort(st)} – ${dateShort(en)}",
        onDismiss = onDone, // closing = decide later: topics wait in the make-up list
        saveLabel = stringResource(R.string.apply),
        onSave = {
            when (choice) {
                "NEXT" -> actions.saveBreak(b, "NEXT")
                "SKIP" -> actions.saveBreak(b, "SKIP")
                "SHIFT" -> actions.saveBreak(b.copy(mode = "SHIFT"))
            }
            onDone()
        },
    ) {
        if (repeating > 0) Text(stringResource(R.string.repeating_auto_skipped, repeating), style = TempoType.caption, color = Tempo.colors.text2)
        RadioCard(choice == "NEXT", stringResource(R.string.place_next), stringResource(R.string.place_next_sub)) { choice = "NEXT" }
        RadioCard(choice == "LIST", stringResource(R.string.decide_each), stringResource(R.string.decide_each_sub)) { choice = "LIST" }
        RadioCard(choice == "SHIFT", stringResource(R.string.mode_shift), stringResource(R.string.mode_shift_sub)) { choice = "SHIFT" }
        RadioCard(choice == "SKIP", stringResource(R.string.skip_all), stringResource(R.string.skip_all_sub)) { choice = "SKIP" }
        Text(stringResource(R.string.decide_later_note), style = TempoType.caption, color = Tempo.colors.text2)
    }
}

/** Radio option card (one of several); [content] is shown only while selected. */
@Composable
fun RadioCard(selected: Boolean, title: String, text: String, content: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = Tempo.colors
    Pressable(
        onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = if (selected) c.accentSoft else c.card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line),
        pressScale = 0.99f, role = androidx.compose.ui.semantics.Role.RadioButton,
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RadioDot(selected)
                Column(Modifier.weight(1f)) {
                    Text(title, style = TempoType.bodyStrong, color = c.text)
                    Text(text, style = TempoType.caption, color = c.text2)
                }
            }
            if (selected && content != null) content()
        }
    }
}

@Composable
fun RadioDot(selected: Boolean) {
    val c = Tempo.colors
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(22.dp)
            .border(if (selected) 7.dp else 2.dp, if (selected) c.accent else c.muted, CircleShape),
    )
}

@Composable
private fun DateBox(label: String, date: LocalDate?, modifier: Modifier) {
    val c = Tempo.colors
    TempoCard(modifier, color = c.bg, radius = 14.dp, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = TempoType.caption, color = c.text2)
        Text(date?.let { dateMedium(it) } ?: "—", style = TempoType.bodyStrong, color = if (date == null) c.muted else c.text)
    }
}
