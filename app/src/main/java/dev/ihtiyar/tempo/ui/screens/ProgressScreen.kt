package dev.ihtiyar.tempo.ui.screens

import dev.ihtiyar.tempo.ui.subjectColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ProgressBar
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.hoursLabel
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.DayOfWeek
import java.time.LocalDate
import androidx.compose.foundation.layout.size
import java.time.temporal.TemporalAdjusters

/** Consecutive days (ending today, or yesterday if today isn't finished) with ≥1 block done and none skipped. */
fun streak(state: AppState): Int {
    fun ok(d: LocalDate): Boolean? {
        val blocks = state.schedule.blocksOn(d)
        if (blocks.isEmpty()) return null // free day: neutral
        val st = blocks.map { state.status(it) }
        return st.any { it == BlockStatus.DONE } && st.none { it == BlockStatus.SKIPPED }
    }
    var d = state.today
    if (ok(d) != true) d = d.minusDays(1)
    var n = 0
    var guard = 0
    val floor = if (state.schedule.usePreset) state.schedule.startDate else state.today.minusDays(400)
    while (guard++ < 800 && !d.isBefore(floor)) {
        when (ok(d)) {
            true -> n++
            false -> return n
            null -> Unit
        }
        d = d.minusDays(1)
    }
    return n
}

@Composable
fun ProgressScreen(state: AppState, actions: AppActions) {
    val c = Tempo.colors

    val monday = state.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekBlocks = (0L..6L).flatMap { state.schedule.blocksOn(monday.plusDays(it)) }
    val target = weekBlocks.sumOf { it.minutes }
    val done = weekBlocks.filter { state.status(it) == BlockStatus.DONE }.sumOf { it.minutes }
    val pct = if (target == 0) 0 else (done * 100 / target)

    // Large screens: study progress on the left, exams on the right.
    TwoPane(gap = 12.dp, leftWeight = 1f, rightWeight = 1.15f, left = {
        Text(stringResource(R.string.tab_progress), style = TempoType.display, color = c.text)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TempoCard(Modifier.weight(1f), color = c.hero, border = if (c.dark) c.line else null) {
                Text(stringResource(R.string.streak), style = TempoType.caption, color = c.heroText2)
                Text(stringResource(R.string.days_n, streak(state)), style = TempoType.number, color = c.heroText)
                Text(stringResource(R.string.streak_hint), style = TempoType.caption.copy(fontWeight = FontWeight.Normal), color = c.heroText2)
            }
            TempoCard(Modifier.weight(1f)) {
                Text(stringResource(R.string.this_week), style = TempoType.caption, color = c.text2)
                Text(hoursLabel(done), style = TempoType.number, color = c.text)
                Text(stringResource(R.string.week_target, hoursLabel(target), pct), style = TempoType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2)
            }
        }

        TempoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.topic_progress), style = TempoType.section.copy(fontSize = 15.sp), color = c.text)
                state.schedule.topicSubjects.forEach { s ->
                    val items = state.schedule.allTopics(s)
                    val n = items.count { state.checks[it.id]?.done == true }
                    val f = if (items.isEmpty()) 0f else n / items.size.toFloat()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(subjectLabel(s), Modifier.weight(1f), style = TempoType.label.copy(fontSize = 13.sp), color = c.text)
                            Text(stringResource(R.string.topic_count, n, items.size, (f * 100).toInt()), style = TempoType.caption.copy(fontSize = 13.sp), color = c.text2)
                        }
                        ProgressBar(f, subjectColor(s), c.track, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }, right = {
        ExamsSection(state, actions)
    })
}
