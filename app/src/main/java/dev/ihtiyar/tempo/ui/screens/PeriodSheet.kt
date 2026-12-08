package dev.ihtiyar.tempo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import dev.ihtiyar.tempo.data.plan.EffPeriod
import dev.ihtiyar.tempo.data.plan.Slot
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.ConfirmDialog
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.RangeCalendar
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoSwitch
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.components.TimeField
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.periodTitle
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.LocalDate
import java.time.LocalTime

/** Create or edit a period: name, dates (optionally moving later periods), daily time slots. */
@Composable
fun PeriodSheet(state: AppState, actions: AppActions, existing: EffPeriod?, onDone: () -> Unit) {
    val c = Tempo.colors
    val schedule = state.schedule
    val last = schedule.periods.lastOrNull()
    val defStart = existing?.start ?: (last?.end?.plusDays(1) ?: state.today)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var subtitle by remember { mutableStateOf(existing?.period?.subtitle.orEmpty()) }
    var start by remember { mutableStateOf<LocalDate?>(defStart) }
    var end by remember { mutableStateOf<LocalDate?>(existing?.end ?: defStart.plusMonths(1).minusDays(1)) }
    var shiftFollowing by remember { mutableStateOf(true) }
    var slots by remember { mutableStateOf(existing?.period?.slots ?: last?.period?.slots?.filter { !it.removed }.orEmpty()) }
    var open by remember { mutableStateOf<Int?>(null) }
    var removeIdx by remember { mutableStateOf<Int?>(null) }
    val laterCount = existing?.let { e -> schedule.periods.count { it.start.isAfter(e.start) } } ?: 0
    val valid = start != null && end != null && !end!!.isBefore(start!!) &&
        slots.filter { !it.removed }.all { LocalTime.parse(it.end).isAfter(LocalTime.parse(it.start)) }

    TempoSheet(
        title = if (existing == null) stringResource(R.string.add_period) else stringResource(R.string.edit_period),
        onDismiss = onDone,
        saveEnabled = valid,
        onSave = {
            actions.savePeriod(existing?.period?.id, title, subtitle, start!!, end!!, slots, shiftFollowing && existing != null)
            onDone()
        },
        destructiveLabel = if (existing != null) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_period_q),
        confirmText = stringResource(R.string.delete_period_text),
        onDestructive = existing?.let { { actions.deletePeriod(it.period.id); onDone() } },
    ) {
        val auto = if (start != null && end != null) periodTitle(start!!, end!!) else ""
        TempoTextField(title, { title = it.take(40) }, stringResource(R.string.period_name), placeholder = auto)
        TempoTextField(subtitle, { subtitle = it.take(60) }, stringResource(R.string.period_subtitle), placeholder = stringResource(R.string.period_subtitle_hint))

        SectionLabel(stringResource(R.string.dates))
        Text(
            if (start != null && end != null) "${dateMedium(start!!)} → ${dateMedium(end!!)}" else "—",
            style = TempoType.bodyStrong, color = c.text,
        )
        RangeCalendar(start, end, initialMonth = java.time.YearMonth.from(defStart), onPick = { d ->
            val s = start
            when {
                s == null || (end != null && end != s) -> { start = d; end = d }
                d.isBefore(s) -> { start = d; end = s }
                else -> end = d
            }
        })
        Text(stringResource(R.string.period_weeks_note), style = TempoType.caption, color = c.text2)
        if (existing != null && laterCount > 0 && start != existing.start) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.shift_following), style = TempoType.bodyStrong, color = c.text)
                    Text(stringResource(R.string.shift_following_sub, laterCount), style = TempoType.caption, color = c.text2)
                }
                TempoSwitch(shiftFollowing, { shiftFollowing = it }, stringResource(R.string.shift_following))
            }
        }

        SectionLabel(stringResource(R.string.time_slots))
        Text(stringResource(R.string.time_slots_help), style = TempoType.caption, color = c.text2)
        slots.forEachIndexed { i, sl ->
            if (sl.removed) return@forEachIndexed
            val isOpen = open == i
            TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp), radius = 14.dp) {
                Pressable({ open = if (isOpen) null else i }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), pressScale = 0.99f) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ColorBar(subjectColor(sl.subject), 28.dp)
                        Column(Modifier.weight(1f)) {
                            Text(subjectLabel(sl.subject), style = TempoType.bodyStrong, color = c.text)
                            Text("${sl.start} – ${sl.end}", style = TempoType.caption, color = c.text2)
                        }
                        Icon(TempoIcons.Edit, null, Modifier.size(18.dp), tint = c.text2)
                    }
                }
                AnimatedVisibility(isOpen) {
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChipFlow {
                            schedule.scheduleSubjects.forEach { id ->
                                Pill(subjectLabel(id), sl.subject == id, {
                                    slots = slots.toMutableList().also { it[i] = sl.copy(subject = id) }
                                }, height = 34.dp, selectedColor = subjectColor(id))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TimeField(stringResource(R.string.start_time), LocalTime.parse(sl.start), { t ->
                                slots = slots.toMutableList().also { it[i] = sl.copy(start = "%02d:%02d".format(t.hour, t.minute)) }
                            }, Modifier.weight(1f))
                            TimeField(stringResource(R.string.end_time), LocalTime.parse(sl.end), { t ->
                                slots = slots.toMutableList().also { it[i] = sl.copy(end = "%02d:%02d".format(t.hour, t.minute)) }
                            }, Modifier.weight(1f))
                        }
                        TempoButton(stringResource(R.string.remove_slot), { removeIdx = i }, kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 38.dp)
                    }
                }
            }
        }
        TempoButton(stringResource(R.string.add_slot), {
            val prevEnd = slots.lastOrNull { !it.removed }?.end?.let(LocalTime::parse) ?: LocalTime.of(9, 0)
            val st = prevEnd.plusMinutes(15)
            slots = slots + Slot(schedule.scheduleSubjects.firstOrNull() ?: "review", "%02d:%02d".format(st.hour, st.minute), st.plusHours(1).let { "%02d:%02d".format(it.hour, it.minute) })
            open = slots.lastIndex
        }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 44.dp)
        if (existing == null) Text(stringResource(R.string.new_period_note), style = TempoType.caption, color = c.text2)
    }

    removeIdx?.let { i ->
        ConfirmDialog(
            stringResource(R.string.remove_slot_q), stringResource(R.string.remove_slot_text), stringResource(R.string.remove_slot),
            onConfirm = { slots = slots.toMutableList().also { it[i] = it[i].copy(removed = true) }; open = null },
            onDismiss = { removeIdx = null },
        )
    }
}
