package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.data.plan.MakeupItem
import dev.ihtiyar.tempo.data.plan.MakeupReason
import dev.ihtiyar.tempo.data.plan.MakeupState
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoDialog
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

/**
 * "Did you finish it?" after a block whose topic was picked from the tick list.
 * Keeps coming back (on every app start) until answered or the topic is ticked by hand.
 */
@Composable
fun TopicPromptHost(state: AppState, actions: AppActions) {
    val b = state.topicPrompts.firstOrNull() ?: return
    var notFinished by remember(b.key) { mutableStateOf(false) }
    if (notFinished) {
        val item = MakeupItem(b, MakeupReason.SKIPPED, null, MakeupState.PENDING, null, null, false, 0)
        PlanSheet(state, actions, listOf(item)) { notFinished = false }
        return
    }
    TopicPromptDialog(state, b, onDone = { actions.completeTopicDay(b) }, onNotFinished = {
        actions.markBlock(b, BlockStatus.SKIPPED)
        notFinished = true
    })
}

@Composable
private fun TopicPromptDialog(state: AppState, b: Block, onDone: () -> Unit, onNotFinished: () -> Unit) {
    val c = Tempo.colors
    val tid = b.topicId ?: return
    val topic = state.schedule.topic(tid)
    val cat = topic?.let { t -> state.schedule.categoriesOf(t.subject).firstOrNull { it.id == t.categoryId }?.title }.orEmpty()
    val progress = state.topicProgress(tid)
    val total = progress?.second ?: 1
    val doneBefore = progress?.first ?: 0
    val day = (doneBefore + 1).coerceAtMost(total)
    val last = day >= total
    val color = subjectColor(b.subject)
    TempoDialog(
        title = if (last) stringResource(R.string.topic_finished_title) else stringResource(R.string.congrats_title),
        subtitle = stringResource(R.string.block_finished_sub, subjectLabel(b.subject), dateShort(b.date), b.start.hm()),
        onDismiss = {}, // must be answered; it returns on next launch anyway
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(TempoIcons.Check, null, Modifier.size(36.dp), tint = color)
            }
        }
        TempoCard(Modifier.fillMaxWidth(), color = c.bg) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cat.isNotBlank()) Text("${subjectLabel(b.subject)} · $cat".uppercase(), style = TempoType.overline, color = c.text2)
                Text(topic?.name ?: b.topic, style = TempoType.heading, color = c.text)
                if (total > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(total.coerceAtMost(12)) { i ->
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(99.dp)).background(if (i < day) color else c.track))
                        }
                    }
                    Text(stringResource(R.string.topic_day_of, day, total), style = TempoType.caption, color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        TempoButton(
            if (last) stringResource(R.string.topic_done_btn) else stringResource(R.string.day_done_btn),
            onDone, Modifier.fillMaxWidth(), height = 52.dp, icon = TempoIcons.Check,
        )
        TempoButton(stringResource(R.string.not_finished), onNotFinished, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 48.dp)
        Text(
            if (last) stringResource(R.string.topic_will_tick) else stringResource(R.string.topic_ticks_on_last),
            style = TempoType.caption, color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}
