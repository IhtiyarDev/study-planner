package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.alarm.Notifications
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ColorBar
import dev.ihtiyar.tempo.ui.components.ColorPicker
import dev.ihtiyar.tempo.ui.components.ConfirmDialog
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.SWATCHES
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.SettingRow
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

@Composable
fun SubjectsScreen(state: AppState, actions: AppActions, onBack: () -> Unit) {
    val c = Tempo.colors
    val schedule = state.schedule
    var editing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.manage_subjects), onBack)
        Text(stringResource(R.string.subjects_intro), style = TempoType.body, color = c.text2)

        SectionLabel(stringResource(R.string.subjects))
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            if (schedule.scheduleSubjects.isEmpty()) {
                SettingRow(stringResource(R.string.no_custom_subjects), stringResource(R.string.no_custom_subjects_sub))
            }
            schedule.scheduleSubjects.forEachIndexed { i, id ->
                if (i > 0) Divider()
                val topics = schedule.allTopics(id).size
                val cats = schedule.categoriesOf(id).size
                SettingRow(
                    subjectLabel(id), stringResource(R.string.subject_counts2, cats, topics),
                    onClick = { editing = id },
                    leading = { ColorBar(subjectColor(id), 26.dp) },
                ) {
                    Icon(TempoIcons.Edit, null, Modifier.size(18.dp), tint = c.text2)
                }
            }
        }
        TempoButton(stringResource(R.string.add_subject), { adding = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = TempoIcons.Plus, height = 48.dp)

        SectionLabel(stringResource(R.string.built_in_content))
        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.built_in_text), style = TempoType.body, color = c.text2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TempoButton(stringResource(R.string.restore_built_in), { confirmRestore = true }, kind = ButtonKind.Outline, height = 40.dp)
                    TempoButton(stringResource(R.string.start_empty), { confirmClear = true }, kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 40.dp)
                }
            }
        }
    }

    editing?.let { id -> SubjectSheet(state, id, actions) { editing = null } }
    if (adding) SubjectSheet(state, null, actions) { adding = false }
    if (confirmRestore) {
        TempoDialogConfirm(
            stringResource(R.string.restore_built_in), stringResource(R.string.restore_built_in_text),
            stringResource(R.string.restore), { actions.restoreBuiltIns() }, { confirmRestore = false },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            stringResource(R.string.start_empty_q), stringResource(R.string.start_empty_text), stringResource(R.string.delete_all),
            onConfirm = { actions.clearAllContent() }, onDismiss = { confirmClear = false },
        )
    }
}

/** Non-destructive confirmation (primary button). */
@Composable
private fun TempoDialogConfirm(title: String, text: String, label: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    dev.ihtiyar.tempo.ui.components.TempoDialog(
        title = title, subtitle = text, onDismiss = onDismiss,
        dismiss = { TempoButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.Ghost) },
        confirm = { TempoButton(label, { onConfirm(); onDismiss() }) },
    )
}

/** Create or edit a subject. [onDone] receives true when the subject was deleted. */
@Composable
fun SubjectSheet(state: AppState, id: String?, actions: AppActions, onDone: (Boolean) -> Unit) {
    val existing = id?.let { state.schedule.subjects[it] }
    val builtInName = if (id != null && !id.startsWith("c:")) stringResource(Notifications.subjectRes(id)) else null
    val shown = existing?.name ?: builtInName.orEmpty()
    var name by remember { mutableStateOf(shown) }
    var color by remember { mutableStateOf(existing?.color ?: SWATCHES[(state.schedule.scheduleSubjects.size + 6) % SWATCHES.size]) }
    val topics = id?.let { state.schedule.allTopics(it).size } ?: 0
    TempoSheet(
        title = if (existing == null) stringResource(R.string.add_subject) else stringResource(R.string.edit_subject),
        onDismiss = { onDone(false) },
        saveEnabled = name.isNotBlank(),
        onSave = {
            val keepDefault = existing != null && existing.name == null && name.trim() == builtInName
            actions.saveSubject(id, if (keepDefault) null else name, color)
            onDone(false)
        },
        destructiveLabel = if (existing != null) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_subject_q, shown),
        confirmText = stringResource(R.string.delete_subject_text2, topics),
        onDestructive = if (existing != null) { { actions.deleteSubject(existing.id); onDone(true) } } else null,
    ) {
        TempoTextField(name, { name = it.take(30) }, stringResource(R.string.subject_name), placeholder = stringResource(R.string.subject_placeholder))
        Text(stringResource(R.string.color), style = TempoType.caption, color = Tempo.colors.text2)
        ColorPicker(color) { color = it }
    }
}
