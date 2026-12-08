package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.settings.PRE_ALERT_CHOICES
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.Segmented
import dev.ihtiyar.tempo.ui.components.SettingRow
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoSwitch
import dev.ihtiyar.tempo.ui.components.TimeField
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.LocalTime

/** Human label for a lead time: "On time", "10 dk", "1 sa". */
@Composable
fun alertLabel(m: Int): String = when {
    m == 0 -> stringResource(R.string.on_time)
    m % 60 == 0 -> stringResource(R.string.dur_hours, (m / 60).toString())
    else -> stringResource(R.string.dur_min, m)
}

/** Multi-select chips for lead times; read-only (dimmed, not tappable) when [onChange] is null. */
@Composable
fun AlertChips(selected: Set<Int>, onChange: ((Set<Int>) -> Unit)?, choices: List<Int> = PRE_ALERT_CHOICES) {
    Box(if (onChange == null) Modifier.alpha(0.55f) else Modifier) {
        ChipFlow {
            choices.forEach { m ->
                val on = m in selected
                Pill((if (on) "✓ " else "") + alertLabel(m), on, { onChange?.invoke(if (on) selected - m else selected + m) }, height = 38.dp)
            }
        }
        // Swallows taps so the general setting can't be changed from a subject's sheet.
        if (onChange == null) Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
}

/** "Example · 09:00 block" line listing when the chosen lead times fire. */
@Composable
fun LeadExample(selected: Set<Int>) {
    val c = Tempo.colors
    val example = LocalTime.of(9, 0)
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.example_block, example.hm()), Modifier.weight(1f), style = TempoType.caption, color = c.text2)
        Text(
            if (selected.isEmpty()) stringResource(R.string.off)
            else selected.sortedDescending().joinToString(" · ") { example.minusMinutes(it.toLong()).hm() },
            style = TempoType.label, color = c.text,
        )
    }
}

/** Master switch card at the top of the Notifications and Alarms pages. */
@Composable
fun MasterSwitchCard(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Tempo.colors
    TempoCard(Modifier.fillMaxWidth(), color = c.hero, border = if (c.dark) c.line else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = TempoType.section, color = c.heroText)
                Text(subtitle, style = TempoType.caption, color = c.heroText2)
            }
            TempoSwitch(checked, onChange, title, width = 52.dp, height = 32.dp)
        }
    }
}

@Composable
fun NotificationsScreen(state: AppState, actions: AppActions, onBack: () -> Unit) {
    val c = Tempo.colors
    val s = state.settings
    var editSubject by remember { mutableStateOf<String?>(null) }

    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.notifications), onBack)

        MasterSwitchCard(
            stringResource(R.string.lesson_notifications), stringResource(R.string.lesson_notifications_sub),
            s.notificationsEnabled, actions::setNotificationsEnabled,
        )

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.pre_alert), Modifier.weight(1f))
            Text(stringResource(R.string.n_selected, s.preAlerts.size), style = TempoType.overline, color = c.accent)
        }
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.pre_alert_help), style = TempoType.body, color = c.text2)
                AlertChips(s.preAlerts, actions::setPreAlerts)
                Divider()
                LeadExample(s.preAlerts)
            }
        }

        SectionLabel(stringResource(R.string.other_notifications))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingRow(stringResource(R.string.end_notification), stringResource(R.string.end_notification_sub), leading = { Icon(TempoIcons.Flag, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.endAlarm, actions::setEndAlarm, stringResource(R.string.end_notification))
            }
            Divider()
            SettingRow(stringResource(R.string.evening_summary), stringResource(R.string.evening_summary_sub), leading = { Icon(TempoIcons.Hourglass, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.eveningSummary, { actions.setEveningSummary(it) }, stringResource(R.string.evening_summary))
            }
            if (s.eveningSummary) {
                Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                    TimeField(stringResource(R.string.summary_time), runCatching { LocalTime.parse(s.summaryTime) }.getOrDefault(LocalTime.of(21, 0)), { actions.setEveningSummary(true, it.hm()) }, Modifier.weight(1f))
                }
            }
            Divider()
            SettingRow(stringResource(R.string.break_reminder), stringResource(R.string.break_reminder_sub), leading = { Icon(TempoIcons.Moon, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.breakReminder, actions::setBreakReminder, stringResource(R.string.break_reminder))
            }
        }

        SectionLabel(stringResource(R.string.per_subject))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            state.schedule.scheduleSubjects.forEachIndexed { i, id ->
                if (i > 0) Divider()
                val own = s.subjectAlerts[id]
                val muted = id in s.notifyMutedSubjects
                SettingRow(
                    subjectLabel(id),
                    when {
                        muted -> stringResource(R.string.notifications_off)
                        own == null -> stringResource(R.string.uses_default) + if (s.preAlerts.isEmpty()) "" else " · " + s.preAlerts.sorted().map { alertLabel(it) }.joinToString(" · ")
                        own.isEmpty() -> stringResource(R.string.no_heads_up)
                        else -> stringResource(R.string.custom_setting) + " · " + own.sorted().map { alertLabel(it) }.joinToString(" · ")
                    },
                    onClick = { editSubject = id },
                    leading = { ColorBar(subjectColor(id), 26.dp) },
                ) { Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text2) }
            }
        }

        // What a heads-up looks like, with its two buttons.
        SectionLabel(stringResource(R.string.notification_preview))
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val sample = state.schedule.scheduleSubjects.firstOrNull()?.let { subjectLabel(it) }.orEmpty()
                Text(stringResource(R.string.app_name), style = TempoType.caption, color = c.text2)
                Text(stringResource(R.string.notif_pre_title, sample, "09:00"), style = TempoType.bodyStrong, color = c.text)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(stringResource(R.string.start_now).uppercase(), style = TempoType.label, color = c.accent)
                    Text(stringResource(R.string.alarm_skip).uppercase(), style = TempoType.label, color = c.accent)
                }
            }
        }
    }

    editSubject?.let { id -> SubjectAlertSheet(state, actions, id) { editSubject = null } }
}

@Composable
private fun SubjectAlertSheet(state: AppState, actions: AppActions, subject: String, onDone: () -> Unit) {
    val c = Tempo.colors
    val s = state.settings
    var custom by remember { mutableStateOf(s.subjectAlerts.containsKey(subject)) }
    var selected by remember { mutableStateOf(s.subjectAlerts[subject] ?: s.preAlerts) }
    var enabled by remember { mutableStateOf(subject !in s.notifyMutedSubjects) }
    TempoSheet(
        title = subjectLabel(subject),
        subtitle = stringResource(R.string.per_subject_sub),
        onDismiss = onDone,
        onSave = {
            actions.setSubjectNotifyMuted(subject, !enabled)
            actions.setSubjectAlerts(subject, if (custom) selected else null)
            onDone()
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.notifications_for_subject), Modifier.weight(1f), style = TempoType.bodyStrong, color = c.text)
            TempoSwitch(enabled, { enabled = it }, stringResource(R.string.notifications_for_subject))
        }
        if (enabled) {
            Segmented(listOf(false, true), custom, { custom = it }, {
                if (it) stringResource(R.string.custom_setting) else stringResource(R.string.uses_default)
            }, height = 36.dp)
            if (custom) {
                AlertChips(selected, { selected = it })
                Text(stringResource(R.string.subject_custom_note), style = TempoType.caption, color = c.text2)
                TempoButton(stringResource(R.string.no_heads_up), { selected = emptySet() }, kind = ButtonKind.Ghost, height = 36.dp)
            } else {
                // "Default" shows the general "Warn before starting" choice itself, read-only.
                AlertChips(s.preAlerts, null)
                Text(
                    if (s.preAlerts.isEmpty()) stringResource(R.string.default_is, stringResource(R.string.off)) + " · " + stringResource(R.string.subject_default_note)
                    else stringResource(R.string.subject_default_note),
                    style = TempoType.caption, color = c.text2,
                )
            }
        }
    }
}
