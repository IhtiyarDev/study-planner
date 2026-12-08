package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.RangeCalendar
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.periodTitle
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.LocalDate

/** First launch: start with the sample plan (choosing when it starts) or with an empty plan. */
@Composable
fun OnboardingScreen(state: AppState, actions: AppActions) {
    val c = Tempo.colors
    val engine = state.engine
    val today = state.today
    val planStart = engine.planStart
    val passed = planStart.isBefore(today)
    var choice by remember { mutableStateOf("SAMPLE") }
    // How the sample plan should start
    var how by remember { mutableStateOf(if (passed) "DATE" else "ORIGINAL") }
    var date by remember { mutableStateOf<LocalDate?>(today.plusMonths(1).withDayOfMonth(1)) }
    var periodId by remember { mutableStateOf(engine.plan.periods.first().id) }

    ScreenColumn(gap = 14.dp) {
        Icon(TempoIcons.Checklist, null, Modifier.size(40.dp), tint = c.accent)
        Text(stringResource(R.string.welcome_title), style = TempoType.display, color = c.text)
        Text(stringResource(R.string.welcome_text), style = TempoType.body, color = c.text2)

        RadioCard(
            choice == "SAMPLE", stringResource(R.string.start_sample), stringResource(R.string.start_sample_sub),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (passed) Text(stringResource(R.string.sample_passed, dateMedium(planStart)), style = TempoType.body, color = c.warnText)
                    SectionLabel(stringResource(R.string.when_start))
                    if (!passed) {
                        RadioCard(how == "ORIGINAL", stringResource(R.string.start_original), dateMedium(planStart)) { how = "ORIGINAL" }
                    }
                    RadioCard(how == "DATE", stringResource(R.string.start_on_date), stringResource(R.string.start_on_date_sub), content = {
                        RangeCalendar(date, null, onPick = { date = it })
                    }) { how = "DATE" }
                    RadioCard(how == "PERIOD", stringResource(R.string.start_from_period), stringResource(R.string.start_from_period_sub), content = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChipFlow {
                                engine.plan.periods.forEach { p ->
                                    val (s, e) = engine.range(p)
                                    Pill(p.subtitle.ifBlank { periodTitle(s, e) }, p.id == periodId, { periodId = p.id }, height = 36.dp)
                                }
                            }
                            RangeCalendar(date, null, onPick = { date = it })
                        }
                    }) { how = "PERIOD" }
                    if (passed) {
                        RadioCard(how == "ASIS", stringResource(R.string.start_as_is), stringResource(R.string.start_as_is_sub)) { how = "ASIS" }
                    }
                }
            },
        ) { choice = "SAMPLE" }

        RadioCard(choice == "EMPTY", stringResource(R.string.start_empty), stringResource(R.string.start_empty_onboard)) { choice = "EMPTY" }

        val ok = choice == "EMPTY" || how == "ORIGINAL" || how == "ASIS" || date != null
        TempoButton(stringResource(R.string.get_started), {
            if (choice == "EMPTY") actions.startEmpty()
            else when (how) {
                "ORIGINAL", "ASIS" -> actions.startSamplePlan(planStart, null)
                "PERIOD" -> actions.startSamplePlan(date!!, periodId)
                else -> actions.startSamplePlan(date!!, null)
            }
        }, Modifier.fillMaxWidth(), height = 52.dp, enabled = ok)
        Text(stringResource(R.string.welcome_later), style = TempoType.caption, color = c.text2)
    }
}
