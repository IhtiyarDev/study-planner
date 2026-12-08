package dev.ihtiyar.tempo.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.alarm.Notifications
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun LocalTime.hm(): String = format(HM)

@Composable
@ReadOnlyComposable
fun appLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

/** Effective schedule for composables that need subject names/colors of user-created subjects. */
val LocalSchedule = androidx.compose.runtime.staticCompositionLocalOf<dev.ihtiyar.tempo.data.plan.Schedule?> { null }

@Composable
fun subjectLabel(id: String): String {
    val custom = LocalSchedule.current?.subjects?.get(id)?.name
    return custom?.takeIf { it.isNotBlank() }
        ?: if (id.startsWith("c:")) "…" else stringResource(Notifications.subjectRes(id))
}

@Composable
fun subjectColor(id: String): androidx.compose.ui.graphics.Color {
    val s = LocalSchedule.current?.subjects?.get(id)
    return s?.let { androidx.compose.ui.graphics.Color(it.color) } ?: dev.ihtiyar.tempo.ui.theme.Tempo.colors.subject(id)
}

/** 150 → "2,5 sa" / "2.5 h", 45 → "45 dk" / "45 min", 435 → "7 sa 15 dk". */
@Composable
fun durationLabel(minutes: Int, compact: Boolean = true): String {
    val locale = appLocale()
    return when {
        minutes < 60 -> stringResource(R.string.dur_min, minutes)
        minutes % 60 == 0 -> stringResource(R.string.dur_hours, (minutes / 60).toString())
        compact && minutes % 30 == 0 -> {
            val nf = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
            stringResource(R.string.dur_hours, nf.format(minutes / 60.0))
        }
        else -> stringResource(R.string.dur_h_m, minutes / 60, minutes % 60)
    }
}

@Composable
fun hoursLabel(minutes: Int): String {
    val nf = NumberFormat.getNumberInstance(appLocale()).apply { maximumFractionDigits = 1 }
    return stringResource(R.string.dur_hours, nf.format(minutes / 60.0))
}

@Composable
fun dayShort(d: DayOfWeek): String =
    d.getDisplayName(TextStyle.SHORT, appLocale()).replace(".", "").replaceFirstChar { it.titlecase(appLocale()) }

@Composable
fun dateLong(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE · d MMMM", appLocale()))
    .replaceFirstChar { it.titlecase(appLocale()) }

@Composable
fun dateShort(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", appLocale()))

@Composable
fun dateMedium(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", appLocale()))

@Composable
fun monthYear(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("LLLL yyyy", appLocale()))
    .replaceFirstChar { it.titlecase(appLocale()) }

/** Localized title of a period, e.g. "Aralık 2027 – Ocak 2028" / "December 2027 – January 2028". */
@Composable
fun periodTitle(start: LocalDate, end: LocalDate): String =
    if (start.month == end.month && start.year == end.year) monthYear(start)
    else if (start.year == end.year) {
        val m = DateTimeFormatter.ofPattern("LLLL", appLocale())
        "${start.format(m).replaceFirstChar { it.titlecase(appLocale()) }} – ${monthYear(end)}"
    } else "${monthYear(start)} – ${monthYear(end)}"
