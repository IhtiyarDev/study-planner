package dev.ihtiyar.tempo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.alarm.AlarmEvent
import dev.ihtiyar.tempo.alarm.AlarmType
import dev.ihtiyar.tempo.alarm.ClockAlarm
import dev.ihtiyar.tempo.alarm.ClockExporter
import dev.ihtiyar.tempo.alarm.ClockKind
import dev.ihtiyar.tempo.alarm.ClockLabels
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.data.settings.ALARM_LEAD_CHOICES
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.Segmented
import dev.ihtiyar.tempo.ui.components.SettingRow
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoDialog
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoSwitch
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.dayShort
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

/** What kind of alert an event is: "Start", "5 min before", "End"… */
@Composable
fun alarmKindLabel(e: AlarmEvent): String = when {
    e.type == AlarmType.END || e.type == AlarmType.END_RING -> stringResource(R.string.kind_end)
    e.type == AlarmType.PRE -> stringResource(R.string.kind_pre)
    e.type == AlarmType.QUIET -> stringResource(R.string.kind_quiet)
    e.type == AlarmType.SNOOZE -> stringResource(R.string.kind_snooze)
    e.leadMinutes > 0 -> stringResource(R.string.lead_before, alertLabel(e.leadMinutes))
    else -> stringResource(R.string.kind_start)
}

/**
 * Settings → Alarms: everything about the ringing, full-screen alarms. [onPickSound] gets the
 * subject whose sound is being chosen, or null for the general alarm sound.
 */
@Composable
fun AlarmSettingsScreen(
    state: AppState,
    actions: AppActions,
    onBack: () -> Unit,
    onExportToClock: (Period, List<ClockAlarm>) -> Unit,
    onOpenClockApp: () -> Unit,
    onPickSound: (String?) -> Unit = {},
    onOpenPermissions: () -> Unit = {},
) {
    val c = Tempo.colors
    val s = state.settings
    val schedule = state.schedule
    val period = schedule.periodFor(state.today) ?: schedule.periods.firstOrNull { it.start.isAfter(state.today) }?.period ?: schedule.periods.lastOrNull()?.period
    var editSubject by remember { mutableStateOf<String?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmSync by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var clockOpen by remember { mutableStateOf(s.clockExportedPeriod != null) }
    val names = mutableMapOf<String, String>()
    schedule.scheduleSubjects.forEach { names[it] = subjectLabel(it) }
    val fPre = stringResource(R.string.clock_label_pre)
    val fStart = stringResource(R.string.clock_label_start)
    val fEnd = stringResource(R.string.clock_label_end)
    val labels = ClockLabels(
        pre = { n, st, m -> String.format(fPre, n, st, m) },
        start = { n, st, en -> String.format(fStart, n, st, en) },
        end = { n, st, en -> String.format(fEnd, n, st, en) },
    )
    val clockAlarms = period?.let { ClockExporter.alarmsFor(it, s, labels) { id -> names[id] ?: id } }.orEmpty()
    // What the app put into the Clock app last time, compared with what the plan needs now.
    val exported = s.clockExportedPeriod != null
    val setKeys = s.clockExportedKeys
    val nowKeys = clockAlarms.map { it.key }.toSet()
    val added = (nowKeys - setKeys).size
    val stale = setKeys - nowKeys

    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.alarms_title), onBack)

        MasterSwitchCard(stringResource(R.string.plan_alarms), stringResource(R.string.plan_alarms_sub), s.alarmsEnabled, actions::setAlarmsEnabled)

        if (!state.permissions.allGood) {
            TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp), color = c.warnBg, border = c.warnLine) {
                SettingRow(stringResource(R.string.permissions), stringResource(R.string.perm_banner), onClick = onOpenPermissions, leading = {
                    Icon(TempoIcons.Shield, null, Modifier.size(20.dp), tint = c.warnIcon)
                }) { Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.warnIcon) }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.alarm_when), Modifier.weight(1f))
            Text(stringResource(R.string.n_selected, s.alarmLeads.size), style = TempoType.overline, color = c.accent)
        }
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.alarm_when_help), style = TempoType.body, color = c.text2)
                AlertChips(s.alarmLeads, actions::setAlarmLeads, ALARM_LEAD_CHOICES)
                Divider()
                LeadExample(s.alarmLeads)
            }
        }
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingRow(stringResource(R.string.end_alarm), stringResource(R.string.end_alarm_sub), leading = { Icon(TempoIcons.Flag, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.endRing, actions::setEndRing, stringResource(R.string.end_alarm))
            }
            Divider()
            SettingRow(stringResource(R.string.sunday_quiet), stringResource(R.string.sunday_quiet_sub), leading = { Icon(TempoIcons.Calendar, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.sundayQuiet, actions::setSundayQuiet, stringResource(R.string.sunday_quiet))
            }
        }

        SectionLabel(stringResource(R.string.sound_section))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingRow(
                stringResource(R.string.alarm_sound),
                s.alarmSoundName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.alarm_sound_default),
                onClick = { onPickSound(null) },
                leading = { Icon(TempoIcons.Alarm, null, Modifier.size(20.dp), tint = c.text2) },
            ) { Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text2) }
            Divider()
            SettingRow(stringResource(R.string.sound_ramp), stringResource(R.string.sound_ramp_sub), leading = {
                Icon(TempoIcons.Chart, null, Modifier.size(20.dp), tint = c.text2)
            }) { TempoSwitch(s.soundRamp, actions::setSoundRamp, stringResource(R.string.sound_ramp)) }
            Divider()
            SettingRow(stringResource(R.string.vibrate), leading = { Icon(TempoIcons.Vibrate, null, Modifier.size(20.dp), tint = c.text2) }) {
                TempoSwitch(s.vibrate, actions::setVibrate, stringResource(R.string.vibrate))
            }
            Divider()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ring_duration), style = TempoType.bodyStrong, color = c.text)
                Segmented(listOf(1, 3, 5, 10), s.ringMinutes, actions::setRingMinutes, { stringResource(R.string.dur_min, it) }, height = 36.dp)
                Text(stringResource(R.string.snooze_length), style = TempoType.bodyStrong, color = c.text)
                Segmented(listOf(5, 10, 15, 20), s.snoozeMinutes, actions::setSnoozeMinutes, { stringResource(R.string.dur_min, it) }, height = 36.dp)
            }
        }

        SectionLabel(stringResource(R.string.per_subject))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            if (schedule.scheduleSubjects.isEmpty()) Text(stringResource(R.string.no_subjects_text), Modifier.padding(14.dp), style = TempoType.body, color = c.text2)
            schedule.scheduleSubjects.forEachIndexed { i, id ->
                if (i > 0) Divider()
                val own = s.subjectAlarmLeads[id]
                val leads = (own ?: s.alarmLeads).sorted().map { alertLabel(it) }.joinToString(" · ")
                val parts = listOfNotNull(
                    if (own == null) stringResource(R.string.uses_default) else stringResource(R.string.custom_setting),
                    leads.takeIf { it.isNotEmpty() } ?: stringResource(R.string.no_alarm_time),
                    stringResource(R.string.own_sound).takeIf { s.subjectSounds.containsKey(id) },
                )
                SettingRow(
                    subjectLabel(id),
                    if (id in s.mutedSubjects) stringResource(R.string.alarms_off) else parts.joinToString(" · "),
                    onClick = { editSubject = id },
                    leading = { ColorBar(subjectColor(id), 26.dp) },
                ) { Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text2) }
            }
        }

        SectionLabel(stringResource(R.string.upcoming_alarms))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            val ringing = state.upcoming.filter { it.rings }.take(5)
            if (ringing.isEmpty()) {
                Text(stringResource(R.string.no_upcoming), Modifier.padding(14.dp), style = TempoType.body, color = c.text2)
            }
            ringing.forEachIndexed { i, e ->
                if (i > 0) Divider()
                SettingRow(
                    "${dateShort(e.triggerAt.toLocalDate())} · ${e.triggerAt.toLocalTime().hm()}",
                    "${alarmKindLabel(e)} · ${subjectLabel(e.subject)} — ${e.topic}",
                    leading = { ColorBar(subjectColor(e.subject), 26.dp) },
                )
            }
        }
        TempoButton(stringResource(R.string.test_alarm), actions::testAlarm, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = TempoIcons.Bell, height = 48.dp)

        // Clock-app backup (collapsed by default)
        SectionLabel(stringResource(R.string.phone_alarms))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingRow(stringResource(R.string.clock_backup), stringResource(R.string.clock_backup_sub), onClick = { clockOpen = !clockOpen }, leading = {
                Icon(TempoIcons.Phone, null, Modifier.size(20.dp), tint = c.text2)
            }) {
                Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp).rotate(if (clockOpen) 90f else 0f), tint = c.text2)
            }
            AnimatedVisibility(clockOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.clock_double_warning), Modifier.fillMaxWidth(), style = TempoType.body, color = c.warnText)
                    if (exported) {
                        // Already set up: show how it stands and offer to sync or delete instead of adding again.
                        val inStep = setKeys.isNotEmpty() && added == 0 && stale.isEmpty()
                        val old = setKeys.isEmpty()
                        TempoCard(
                            Modifier.fillMaxWidth(),
                            color = if (inStep) c.success.copy(alpha = 0.12f) else c.warnBg,
                            border = if (inStep) c.success.copy(alpha = 0.45f) else c.warnLine,
                            radius = 14.dp,
                            padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(if (inStep) TempoIcons.Check else TempoIcons.Info, null, Modifier.size(20.dp), tint = if (inStep) c.success else c.warnIcon)
                                Text(
                                    when {
                                        old -> stringResource(R.string.clock_status_old)
                                        inStep -> stringResource(R.string.clock_status_ok, setKeys.size)
                                        else -> stringResource(R.string.clock_status_changed, added, stale.size)
                                    },
                                    style = TempoType.body, color = if (inStep) c.text else c.warnText,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TempoButton(
                                stringResource(R.string.clock_sync), { confirmSync = true }, Modifier.weight(1f),
                                kind = if (inStep) ButtonKind.Outline else ButtonKind.Primary, icon = TempoIcons.Refresh, height = 44.dp,
                                enabled = period != null && clockAlarms.isNotEmpty(),
                            )
                            TempoButton(
                                stringResource(R.string.clock_delete), { confirmDelete = true }, Modifier.weight(1f),
                                kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 44.dp,
                            )
                        }
                    } else if (period != null) {
                        TempoButton(
                            stringResource(R.string.phone_alarms_button, clockAlarms.size),
                            { confirmExport = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = TempoIcons.Alarm,
                            height = 44.dp, enabled = clockAlarms.isNotEmpty(),
                        )
                    }
                }
            }
        }
    }

    editSubject?.let { id -> SubjectAlarmSheet(state, actions, id, onPickSound) { editSubject = null } }

    if (confirmSync && period != null) {
        TempoDialog(
            title = stringResource(R.string.clock_sync_title),
            subtitle = stringResource(R.string.clock_sync_text, clockAlarms.size),
            onDismiss = { confirmSync = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmSync = false }, kind = ButtonKind.Ghost) },
            confirm = {
                TempoButton(stringResource(R.string.clock_sync_button, clockAlarms.size), {
                    confirmSync = false
                    onExportToClock(period, clockAlarms)
                })
            },
        ) {
            if (stale.isNotEmpty()) {
                Text(stringResource(R.string.clock_sync_stale), style = TempoType.body, color = c.warnText)
                stale.sorted().forEach { k ->
                    val parts = k.split('|')
                    val days = parts.getOrNull(1).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.map { java.time.DayOfWeek.of(it) }
                    Column {
                        Text("${parts.getOrNull(0).orEmpty()} · ${parts.getOrNull(2).orEmpty()}", style = TempoType.bodyStrong, color = c.text)
                        Text(days.map { dayShort(it) }.joinToString(" "), style = TempoType.caption, color = c.text2)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        TempoDialog(
            title = stringResource(R.string.clock_delete_title),
            subtitle = stringResource(R.string.clock_delete_text, setKeys.size.takeIf { it > 0 } ?: clockAlarms.size),
            onDismiss = { confirmDelete = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmDelete = false }, kind = ButtonKind.Ghost) },
            confirm = {
                TempoButton(stringResource(R.string.clock_open_delete), {
                    confirmDelete = false
                    actions.clockExported(null)
                    onOpenClockApp()
                }, kind = ButtonKind.Danger)
            },
        )
    }

    if (confirmExport && period != null) {
        TempoDialog(
            title = stringResource(R.string.phone_alarms_confirm_title),
            subtitle = stringResource(R.string.phone_alarms_confirm_text),
            onDismiss = { confirmExport = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmExport = false }, kind = ButtonKind.Ghost) },
            confirm = {
                TempoButton(stringResource(R.string.add_alarms), {
                    confirmExport = false
                    onExportToClock(period, clockAlarms)
                })
            },
        ) {
            clockAlarms.forEach { al ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ColorBar(subjectColor(al.subject), 22.dp)
                    Text(al.time.hm(), style = TempoType.bodyStrong, color = c.text)
                    Text(
                        "${subjectLabel(al.subject)} · " + when (al.kind) {
                            ClockKind.PRE -> stringResource(R.string.kind_early)
                            ClockKind.START -> stringResource(R.string.kind_start)
                            ClockKind.END -> stringResource(R.string.kind_end)
                        } + " · ${al.days.map { dayShort(it) }.joinToString(" ")}",
                        style = TempoType.caption, color = c.text2,
                    )
                }
            }
        }
    }
}

/** Bottom sheet with one subject's own alarm setup: on/off, alarm times, sound and end-of-block alarm. */
@Composable
private fun SubjectAlarmSheet(state: AppState, actions: AppActions, subject: String, onPickSound: (String?) -> Unit, onDone: () -> Unit) {
    val c = Tempo.colors
    val s = state.settings
    var enabled by remember { mutableStateOf(subject !in s.mutedSubjects) }
    var customLeads by remember { mutableStateOf(s.subjectAlarmLeads.containsKey(subject)) }
    var leads by remember { mutableStateOf(s.alarmLeadsFor(subject)) }
    var endRing by remember { mutableStateOf(s.subjectEndRing[subject]) }
    // The sound is saved as soon as it is picked; going back to "Default" removes it on Save.
    val sound = s.subjectSounds[subject]
    var customSound by remember(sound != null) { mutableStateOf(sound != null) }
    TempoSheet(
        title = subjectLabel(subject),
        subtitle = stringResource(R.string.alarm_subject_sub),
        onDismiss = onDone,
        onSave = {
            actions.setSubjectAlarm(subject, enabled, if (customLeads) leads else null, endRing)
            if (!customSound && sound != null) actions.setSubjectSound(subject, null, null)
            onDone()
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alarms_for_subject), Modifier.weight(1f), style = TempoType.bodyStrong, color = c.text)
            TempoSwitch(enabled, { enabled = it }, stringResource(R.string.alarms_for_subject))
        }
        if (enabled) {
            SectionLabel(stringResource(R.string.alarm_when))
            Segmented(listOf(false, true), customLeads, { customLeads = it }, {
                if (it) stringResource(R.string.custom_setting) else stringResource(R.string.uses_default)
            }, height = 36.dp)
            if (customLeads) AlertChips(leads, { leads = it }, ALARM_LEAD_CHOICES) else AlertChips(s.alarmLeads, null, ALARM_LEAD_CHOICES)

            SectionLabel(stringResource(R.string.alarm_sound))
            Segmented(listOf(false, true), customSound, { customSound = it }, {
                if (it) stringResource(R.string.custom_setting) else stringResource(R.string.uses_default)
            }, height = 36.dp)
            if (customSound) {
                TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                    SettingRow(
                        stringResource(R.string.choose_sound),
                        sound?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.sound_not_chosen),
                        onClick = { onPickSound(subject) },
                        leading = { Icon(TempoIcons.Alarm, null, Modifier.size(20.dp), tint = c.text2) },
                    ) { Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text2) }
                }
            }

            SectionLabel(stringResource(R.string.end_alarm))
            Segmented(listOf<Boolean?>(null, true, false), endRing, { endRing = it }, {
                when (it) {
                    null -> stringResource(R.string.uses_default)
                    true -> stringResource(R.string.switch_on)
                    false -> stringResource(R.string.off)
                }
            }, height = 36.dp)
        }
    }
}
