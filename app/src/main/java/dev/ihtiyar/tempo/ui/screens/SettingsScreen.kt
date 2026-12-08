package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.settings.ThemeMode
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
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
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.dayShort
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.DayOfWeek
import java.time.LocalTime

/** Language tags offered in-app; "" = follow the system. */
val LANGUAGES = listOf("", "tr", "en")

/** The main settings page: links to Notifications, Alarms and Permissions, then plan, look and data. */
@Composable
fun SettingsScreen(
    state: AppState,
    actions: AppActions,
    language: String,
    versionName: String,
    onLanguage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAlarms: () -> Unit,
    onManageSubjects: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenBreaks: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val c = Tempo.colors
    val s = state.settings
    var confirmReset by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }
    var moveStart by remember { mutableStateOf(false) }
    var confirmClearProgram by remember { mutableStateOf(false) }
    var makeupDay by remember { mutableStateOf(false) }

    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.settings_title), onBack)

        SectionLabel(stringResource(R.string.alerts_section))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            LinkRow(TempoIcons.Bell, stringResource(R.string.notifications), stringResource(R.string.notifications_link_sub), onOpenNotifications)
            Divider()
            LinkRow(TempoIcons.Alarm, stringResource(R.string.alarms_title), stringResource(R.string.alarms_link_sub), onOpenAlarms)
            Divider()
            val p = state.permissions
            LinkRow(
                TempoIcons.Shield, stringResource(R.string.permissions),
                stringResource(if (p.allGood && p.batteryUnrestricted) R.string.permissions_ok else R.string.permissions_missing),
                onOpenPermissions,
            )
        }

        SectionLabel(stringResource(R.string.plan_section))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            if (s.usePresetPlan) {
                LinkRow(TempoIcons.Calendar, stringResource(R.string.plan_start), stringResource(R.string.plan_start_sub, dateMedium(state.schedule.startDate))) { moveStart = true }
            } else {
                SettingRow(stringResource(R.string.restore_program), stringResource(R.string.restore_program_sub), onClick = actions::restoreProgram, leading = {
                    Icon(TempoIcons.Calendar, null, Modifier.size(20.dp), tint = c.accent)
                })
            }
            Divider()
            LinkRow(TempoIcons.Checklist, stringResource(R.string.manage_subjects), stringResource(R.string.manage_subjects_sub), onManageSubjects)
            Divider()
            LinkRow(TempoIcons.Plane, stringResource(R.string.breaks), stringResource(R.string.breaks_link_sub, state.schedule.custom.breaks.size), onOpenBreaks)
            Divider()
            LinkRow(
                TempoIcons.Refresh, stringResource(R.string.makeup_day),
                if (s.makeupDayEnabled) "${dayShort(DayOfWeek.of(s.makeupDay))} · ${s.makeupStart}–${s.makeupEnd}" else stringResource(R.string.off),
            ) { makeupDay = true }
            if (s.usePresetPlan) {
                Divider()
                SettingRow(stringResource(R.string.clear_program), stringResource(R.string.clear_program_sub), onClick = { confirmClearProgram = true }, leading = {
                    Icon(TempoIcons.Trash, null, Modifier.size(20.dp), tint = c.danger)
                })
            }
        }
        Text(stringResource(R.string.customize_hint), style = TempoType.caption, color = c.text2)

        SectionLabel(stringResource(R.string.appearance))
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LabeledIcon(TempoIcons.Moon, stringResource(R.string.theme))
                Segmented(ThemeMode.entries.toList(), s.theme, actions::setTheme, {
                    when (it) {
                        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        ThemeMode.DARK -> stringResource(R.string.theme_dark)
                    }
                })
                LabeledIcon(TempoIcons.Globe, stringResource(R.string.language))
                Segmented(LANGUAGES, language, onLanguage, {
                    when (it) {
                        "tr" -> "Türkçe"
                        "en" -> "English"
                        else -> stringResource(R.string.theme_system)
                    }
                })
                Text(stringResource(R.string.language_note), style = TempoType.caption, color = c.text2)
            }
        }

        SectionLabel(stringResource(R.string.data_section))
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.data_text), style = TempoType.body, color = c.text2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TempoButton(stringResource(R.string.backup_export), onExport, Modifier.weight(1f), kind = ButtonKind.Soft, height = 44.dp)
                    TempoButton(stringResource(R.string.backup_import), { confirmImport = true }, Modifier.weight(1f), kind = ButtonKind.Outline, height = 44.dp)
                }
                Text(stringResource(R.string.backup_hint), style = TempoType.caption, color = c.text2)
                TempoButton(stringResource(R.string.reset_progress), { confirmReset = true }, kind = ButtonKind.Danger, icon = TempoIcons.Trash)
            }
        }

        SectionLabel(stringResource(R.string.about))
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${stringResource(R.string.app_name)} $versionName", style = TempoType.heading, color = c.text)
                Text(stringResource(R.string.about_text), style = TempoType.body, color = c.text2)
            }
        }
    }

    if (makeupDay) MakeupDaySheet(state, actions) { makeupDay = false }

    if (moveStart) {
        var d by remember { mutableStateOf<java.time.LocalDate?>(state.schedule.startDate) }
        dev.ihtiyar.tempo.ui.components.TempoDialog(
            title = stringResource(R.string.plan_start),
            subtitle = stringResource(R.string.plan_start_help),
            onDismiss = { moveStart = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { moveStart = false }, kind = ButtonKind.Ghost) },
            confirm = { TempoButton(stringResource(R.string.save), { d?.let(actions::moveSamplePlan); moveStart = false }, enabled = d != null) },
        ) {
            dev.ihtiyar.tempo.ui.components.RangeCalendar(d, null, onPick = { d = it })
        }
    }
    if (confirmClearProgram) {
        dev.ihtiyar.tempo.ui.components.ConfirmDialog(
            stringResource(R.string.clear_program_q), stringResource(R.string.clear_program_text), stringResource(R.string.clear_program),
            onConfirm = actions::clearProgram, onDismiss = { confirmClearProgram = false },
        )
    }

    if (confirmImport) {
        dev.ihtiyar.tempo.ui.components.TempoDialog(
            title = stringResource(R.string.backup_import),
            subtitle = stringResource(R.string.backup_import_text),
            onDismiss = { confirmImport = false },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmImport = false }, kind = ButtonKind.Ghost) },
            confirm = { TempoButton(stringResource(R.string.choose_file), { confirmImport = false; onImport() }) },
        )
    }

    if (confirmReset) {
        dev.ihtiyar.tempo.ui.components.TempoDialog(
            title = stringResource(R.string.reset_q),
            subtitle = stringResource(R.string.reset_text),
            onDismiss = { confirmReset = false },
            confirm = { TempoButton(stringResource(R.string.reset_progress), { actions.resetProgress(); confirmReset = false }, kind = ButtonKind.Danger) },
            dismiss = { TempoButton(stringResource(R.string.cancel), { confirmReset = false }, kind = ButtonKind.Ghost) },
        )
    }
}

/** A row that opens another page or sheet. */
@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val c = Tempo.colors
    SettingRow(title, subtitle, onClick = onClick, leading = { Icon(icon, null, Modifier.size(20.dp), tint = c.accent) }) {
        Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text2)
    }
}

@Composable
private fun LabeledIcon(icon: ImageVector, text: String) {
    val c = Tempo.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = c.text2)
        Text(text, style = TempoType.bodyStrong, color = c.text)
    }
}

/** Bottom sheet for the weekly make-up time. */
@Composable
private fun MakeupDaySheet(state: AppState, actions: AppActions, onDone: () -> Unit) {
    val c = Tempo.colors
    val s = state.settings
    var on by remember { mutableStateOf(s.makeupDayEnabled) }
    var day by remember { mutableStateOf(s.makeupDay) }
    var start by remember { mutableStateOf(LocalTime.parse(s.makeupStart)) }
    var end by remember { mutableStateOf(LocalTime.parse(s.makeupEnd)) }
    TempoSheet(
        title = stringResource(R.string.makeup_day),
        subtitle = stringResource(R.string.makeup_day_sub),
        onDismiss = onDone,
        onSave = { actions.setMakeupDay(on, day, start.hm(), end.hm()); onDone() },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.makeup_day), Modifier.weight(1f), style = TempoType.bodyStrong, color = c.text)
            TempoSwitch(on, { on = it }, stringResource(R.string.makeup_day))
        }
        if (on) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEach { d ->
                    Pill(dayShort(d), d.value == day, { day = d.value }, Modifier.weight(1f), height = 38.dp, shape = RoundedCornerShape(12.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField(stringResource(R.string.start_time), start, { start = it }, Modifier.weight(1f))
                TimeField(stringResource(R.string.end_time), end, { end = it }, Modifier.weight(1f))
            }
        }
    }
}
