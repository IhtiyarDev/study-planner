package dev.ihtiyar.tempo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.ExamScore
import dev.ihtiyar.tempo.data.exam.ExamPresets
import dev.ihtiyar.tempo.data.exam.ExamResult
import dev.ihtiyar.tempo.data.exam.ExamSection
import dev.ihtiyar.tempo.data.exam.ExamSubject
import dev.ihtiyar.tempo.data.exam.ExamTemplate
import dev.ihtiyar.tempo.data.exam.decodeResults
import dev.ihtiyar.tempo.data.exam.encodeResults
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.appLocale
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.ConfirmDialog
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.RangeCalendar
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.Segmented
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.components.readableOn
import dev.ihtiyar.tempo.ui.dateMedium
import dev.ihtiyar.tempo.ui.dateShort
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// ---------------------------------------------------------------------------------------------- helpers

@Composable
private fun fmt(v: Double): String = NumberFormat.getNumberInstance(appLocale()).apply { maximumFractionDigits = 2 }.format(v)

private fun ExamScore.res() = decodeResults(results)
private fun penaltyOf(state: AppState, e: ExamScore) = state.examTemplates.firstOrNull { it.id == e.templateId }?.penalty ?: 4.0

/** Value of the chosen series ("" = total, "s:Name" = section, else subject) for an exam; null if not taken. */
private fun seriesValue(state: AppState, e: ExamScore, series: String): Double? {
    if (series.isEmpty()) return e.net
    val pen = penaltyOf(state, e)
    val rs = e.res()
    val pick = if (series.startsWith("s:")) rs.filter { it.section == series.drop(2) } else rs.filter { it.subject == series }
    val nets = pick.mapNotNull { it.net(pen) }
    return if (nets.isEmpty()) null else nets.sum()
}

private enum class ChartMode { TIME, COUNT }

private val TIME_RANGES = listOf(7L to "1H", 14L to "2H", 30L to "1A", 60L to "2A", 90L to "3A", 180L to "6A", 365L to "1Y")
private val COUNT_RANGES = listOf(5, 10, 20, 50, 100)

// ---------------------------------------------------------------------------------------------- section on Progress

/** The whole exams area of the Progress screen: selector, chart and the expandable list (last on the page). */
@Composable
fun ExamsSection(state: AppState, actions: AppActions, initialOpen: Long? = null) {
    val c = Tempo.colors
    val used = state.exams.mapNotNull { it.templateId }.distinct()
    var templateId by remember { mutableStateOf<String?>(null) }
    val current = templateId ?: state.exams.lastOrNull()?.templateId
    val template = state.examTemplates.firstOrNull { it.id == current }
    var picking by remember { mutableStateOf<String?>(null) } // "filter" | "new"
    var entry by remember { mutableStateOf<Pair<ExamTemplate, ExamScore?>?>(null) }
    var series by remember(current) { mutableStateOf("") }
    var mode by remember { mutableStateOf(ChartMode.TIME) }
    var days by remember { mutableStateOf(90L) }
    var count by remember { mutableStateOf(10) }

    val ofTemplate = state.exams.filter { if (current == null) it.templateId == null else it.templateId == current }.sortedBy { it.date }
    val inRange = when (mode) {
        ChartMode.TIME -> ofTemplate.filter { ChronoUnit.DAYS.between(LocalDate.parse(it.date), state.today) < days }
        ChartMode.COUNT -> ofTemplate.takeLast(count)
    }

    Row(
        Modifier.fillMaxWidth().padding(top = if (isWide) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.exams_title), Modifier.weight(1f), style = TempoType.section.copy(fontSize = 18.sp), color = c.text)
        TempoButton(stringResource(R.string.add_exam), { picking = "new" }, kind = ButtonKind.Primary, icon = TempoIcons.Plus, height = 40.dp)
    }
    if (state.exams.isEmpty()) {
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
            Text(stringResource(R.string.exams_empty), style = TempoType.body, color = c.text2)
        }
        ExamDialogs(state, actions, picking, { picking = null }, { t -> templateId = t.id; entry = t to null }, entry) { entry = null }
        return
    }

    // Exam type selector
    Pressable({ picking = "filter" }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = c.card, border = BorderStroke(1.dp, c.line)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(template?.name ?: stringResource(R.string.old_entries), Modifier.weight(1f), style = TempoType.bodyStrong, color = c.text)
            Text(stringResource(R.string.n_exams, ofTemplate.size), style = TempoType.caption, color = c.text2)
            Icon(TempoIcons.ChevronDown, null, Modifier.padding(start = 6.dp).size(18.dp), tint = c.text2)
        }
    }

    // Series chips: total, sections, subjects
    if (template != null) {
        val chips = buildList {
            add("" to stringResource(R.string.total))
            if (template.sections.size > 1) template.sections.forEach { add("s:${it.name}" to it.name) }
            template.sections.flatMap { s -> s.subjects }.map { it.name }.distinct()
                .filter { n -> template.sections.none { it.name == n } || template.sections.size == 1 }
                .forEach { add(it to it) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { (k, label) -> Pill(label, series == k, { series = k }, height = 36.dp) }
        }
    }
    Segmented(ChartMode.entries.toList(), mode, { mode = it }, {
        if (it == ChartMode.TIME) stringResource(R.string.by_time) else stringResource(R.string.by_count)
    }, height = 36.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (mode == ChartMode.TIME) TIME_RANGES.forEach { (d, l) -> Pill(rangeLabel(l), days == d, { days = d }, height = 34.dp) }
        else COUNT_RANGES.forEach { n -> Pill(stringResource(R.string.last_n, n), count == n, { count = n }, height = 34.dp) }
    }

    val points = inRange.mapNotNull { e -> seriesValue(state, e, series)?.let { e to it } }
    ExamChart(state, points, template?.color?.let { Color(it) } ?: c.accent, aggregate = mode == ChartMode.TIME && days >= 180)

    // List: last element of the page; 10 rows visible, the rest scroll inside.
    SectionLabel(stringResource(R.string.exams_list_header, ofTemplate.size))
    ExamList(state, actions, ofTemplate.reversed(), initialOpen) { e -> entry = (state.examTemplates.firstOrNull { it.id == e.templateId } ?: legacyTemplate()) to e }

    ExamDialogs(state, actions, picking, { picking = null }, { t ->
        if (picking == "filter") templateId = t.id else { templateId = t.id; entry = t to null }
    }, entry) { entry = null }
}

@Composable
private fun rangeLabel(code: String): String = when (code.last()) {
    'H' -> stringResource(R.string.range_weeks, code.dropLast(1).toInt())
    'A' -> stringResource(R.string.range_months, code.dropLast(1).toInt())
    else -> stringResource(R.string.range_year)
}

private fun legacyTemplate() = ExamTemplate("", "", "", 0xFF475569, 4.0, emptyList())

@Composable
private fun ExamDialogs(
    state: AppState,
    actions: AppActions,
    picking: String?,
    onClosePicker: () -> Unit,
    onPicked: (ExamTemplate) -> Unit,
    entry: Pair<ExamTemplate, ExamScore?>?,
    onCloseEntry: () -> Unit,
) {
    var editTemplate by remember { mutableStateOf<ExamTemplate?>(null) }
    if (picking != null) {
        TemplatePicker(state, onDismiss = onClosePicker, onEdit = { editTemplate = it }, onNew = {
            editTemplate = ExamTemplate("", "", "", 0xFF2B4AD6, 4.0, listOf(ExamSection("", listOf(ExamSubject("", 20)))))
        }) { t -> onPicked(t); onClosePicker() }
    }
    editTemplate?.let { t -> TemplateEditor(state, actions, t) { editTemplate = null } }
    entry?.let { (t, e) -> ExamEntrySheet(state, actions, t, e, onCloseEntry) }
}

// ---------------------------------------------------------------------------------------------- chart

/** Line chart that scrolls sideways when there are many points; tap a point for details. */
@Composable
private fun ExamChart(state: AppState, raw: List<Pair<ExamScore, Double>>, color: Color, aggregate: Boolean) {
    val c = Tempo.colors
    // Long ranges are summarised as weekly averages so the line stays readable.
    val pts: List<Pair<String, Double>> = if (aggregate && raw.size > 20) {
        raw.groupBy { LocalDate.parse(it.first.date).with(java.time.DayOfWeek.MONDAY) }
            .toSortedMap().map { (wk, l) -> wk.toString() to l.map { it.second }.average() }
    } else raw.map { it.first.date to it.second }
    var selected by remember(pts) { mutableStateOf(pts.lastIndex) }

    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(start = 0.dp, end = 0.dp, top = 14.dp, bottom = 10.dp)) {
        if (pts.isEmpty()) {
            Text(stringResource(R.string.no_exams_in_range), Modifier.padding(horizontal = 14.dp, vertical = 30.dp), style = TempoType.body, color = c.text2)
            return@TempoCard
        }
        val values = pts.map { it.second }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Stat(stringResource(R.string.average), fmt(values.average()), c.text, Modifier.weight(1f))
            Stat(stringResource(R.string.best), fmt(values.max()), c.success, Modifier.weight(1f))
            val diff = values.last() - values.first()
            Stat(stringResource(R.string.change), (if (diff >= 0) "+" else "") + fmt(diff), if (diff >= 0) c.success else c.danger, Modifier.weight(1f))
        }
        val step = 46.dp
        val density = LocalDensity.current
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            val width = maxOf(maxWidth, step * pts.size)
            val scroll = rememberScrollState()
            LaunchedEffect(pts.size) { scroll.scrollTo(scroll.maxValue) }
            Box(Modifier.horizontalScroll(scroll)) {
                val lo = (values.min() - 5).coerceAtLeast(0.0)
                val hi = values.max() + 5
                Canvas(
                    Modifier
                        .width(width)
                        .height(150.dp)
                        .pointerInput(pts) {
                            detectTapGestures { o ->
                                val stepPx = size.width / pts.size.toFloat()
                                selected = (o.x / stepPx).toInt().coerceIn(0, pts.lastIndex)
                            }
                        },
                ) {
                    val stepPx = size.width / pts.size
                    val h = size.height - 20.dp.toPx()
                    fun y(v: Double) = (h - ((v - lo) / (hi - lo)).toFloat() * (h - 16.dp.toPx())).toFloat()
                    for (g in 0..2) {
                        val gy = 8.dp.toPx() + g * (h - 8.dp.toPx()) / 2
                        drawLine(c.lineSoft, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
                    }
                    val path = Path()
                    pts.forEachIndexed { i, (_, v) ->
                        val x = stepPx * i + stepPx / 2
                        if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
                    }
                    drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    pts.forEachIndexed { i, (_, v) ->
                        val x = stepPx * i + stepPx / 2
                        if (i == selected) {
                            drawCircle(c.card, 8.dp.toPx(), Offset(x, y(v)))
                            drawCircle(color, 8.dp.toPx(), Offset(x, y(v)), style = Stroke(3.dp.toPx()))
                        } else drawCircle(color, 4.dp.toPx(), Offset(x, y(v)))
                    }
                }
                // sparse date labels
                val every = maxOf(1, pts.size / 6)
                pts.forEachIndexed { i, (d, _) ->
                    if (i % every == 0 || i == pts.lastIndex) {
                        Text(
                            dateShort(LocalDate.parse(d)),
                            Modifier.offset { IntOffset((with(density) { (width / pts.size).toPx() } * i).toInt(), with(density) { 134.dp.roundToPx() }) }.width(width / pts.size),
                            style = TempoType.caption.copy(fontSize = 10.sp), color = c.muted, textAlign = TextAlign.Center, maxLines = 1,
                        )
                    }
                }
            }
        }
        pts.getOrNull(selected)?.let { (d, v) ->
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Text(
                    (if (aggregate && raw.size > 20) stringResource(R.string.week_of, dateShort(LocalDate.parse(d))) else dateMedium(LocalDate.parse(d))) + " · " + stringResource(R.string.net_value, fmt(v)),
                    Modifier.padding(start = 8.dp).weight(1f), style = TempoType.label, color = c.text,
                )
                if (pts.size > 7) Text(stringResource(R.string.swipe_more), style = TempoType.caption, color = c.muted)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = TempoType.caption, color = Tempo.colors.text2)
        Text(value, style = TempoType.heading.copy(fontSize = 20.sp), color = color)
    }
}

// ---------------------------------------------------------------------------------------------- list

@Composable
private fun ExamList(state: AppState, actions: AppActions, exams: List<ExamScore>, initialOpen: Long?, onEdit: (ExamScore) -> Unit) {
    val c = Tempo.colors
    var open by remember { mutableStateOf(initialOpen) }
    var deleting by remember { mutableStateOf<ExamScore?>(null) }
    val rowH = 58.dp
    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Column(
            Modifier
                .heightIn(max = rowH * 10 + (if (open != null) 360.dp else 0.dp))
                .verticalScroll(rememberScrollState()),
        ) {
            exams.forEachIndexed { i, e ->
                if (i > 0) Divider()
                val isOpen = open == e.id
                Column(Modifier.animateContentSize().background(if (isOpen) c.accentSoft else Color.Transparent)) {
                    Pressable({ open = if (isOpen) null else e.id }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp), pressScale = 1f) {
                        Row(Modifier.fillMaxWidth().heightIn(min = rowH).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    dateShort(LocalDate.parse(e.date)) + if (e.title.isNotBlank()) " · ${e.title}" else "",
                                    style = TempoType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                val pen = penaltyOf(state, e)
                                val bySection = e.res().groupBy { it.section }.mapNotNull { (s, l) -> l.mapNotNull { it.net(pen) }.takeIf { it.isNotEmpty() }?.let { s to it.sum() } }
                                if (bySection.size > 1) {
                                    Text(bySection.map { (s, v) -> "${abbrev(s)} ${fmt(v)}" }.joinToString(" · "), style = TempoType.caption, color = c.text2, maxLines = 1)
                                }
                            }
                            if (e.note.isNotBlank()) Icon(TempoIcons.Edit, null, Modifier.padding(end = 8.dp).size(14.dp), tint = c.warnIcon)
                            Text(fmt(e.net), style = TempoType.heading, color = c.text)
                            Icon(TempoIcons.ChevronDown, null, Modifier.padding(start = 6.dp).size(18.dp), tint = c.muted)
                        }
                    }
                    AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        ExamDetail(state, e, onEdit = { onEdit(e) }, onDelete = { deleting = e })
                    }
                }
            }
        }
    }
    deleting?.let { e ->
        ConfirmDialog(stringResource(R.string.delete_exam_q), "${dateMedium(LocalDate.parse(e.date))} · ${fmt(e.net)}", stringResource(R.string.delete),
            onConfirm = { actions.deleteExam(e.id); open = null }, onDismiss = { deleting = null })
    }
}

private fun abbrev(s: String) = if (s.contains(' ')) s.split(' ', '-').filter { it.isNotBlank() }.joinToString("") { it.first().uppercase() } else s

@Composable
private fun ExamDetail(state: AppState, e: ExamScore, onEdit: () -> Unit, onDelete: () -> Unit) {
    val c = Tempo.colors
    val pen = penaltyOf(state, e)
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val est = ExamPresets.estimate(e.templateId, e.net, e.level)
        if (est != null) Text(stringResource(R.string.estimated_score, fmt(est), e.level ?: ""), style = TempoType.caption, color = c.text2)
        e.res().groupBy { it.section }.forEach { (section, rows) ->
            Row(Modifier.fillMaxWidth()) {
                Text(section.uppercase(), Modifier.weight(1f), style = TempoType.overline, color = c.text2)
                listOf(stringResource(R.string.col_correct), stringResource(R.string.col_wrong), stringResource(R.string.col_blank), "NET").forEachIndexed { i, h -> Text(h, Modifier.width(if (i == 3) 52.dp else 30.dp), style = TempoType.overline, color = c.muted, textAlign = if (i == 3) TextAlign.End else TextAlign.Center) }
            }
            rows.forEach { r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.subject, Modifier.weight(1f), style = TempoType.label, color = c.text)
                    val taken = r.correct != null || r.wrong != null
                    Text(if (taken) "${r.correct ?: 0}" else "–", Modifier.width(30.dp), style = TempoType.label, color = c.success, textAlign = TextAlign.Center)
                    Text(if (taken) "${r.wrong ?: 0}" else "–", Modifier.width(30.dp), style = TempoType.label, color = c.danger, textAlign = TextAlign.Center)
                    Text(if (taken) "${r.blank}" else "–", Modifier.width(30.dp), style = TempoType.label, color = c.muted, textAlign = TextAlign.Center)
                    Text(r.net(pen)?.let { fmt(it) } ?: "–", Modifier.width(52.dp), style = TempoType.bodyStrong, color = c.text, textAlign = TextAlign.End)
                }
            }
        }
        if (e.note.isNotBlank()) {
            Text(
                e.note, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.warnBg).border(1.dp, c.warnLine, RoundedCornerShape(12.dp)).padding(10.dp),
                style = TempoType.body, color = c.warnText,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TempoButton(stringResource(R.string.edit), onEdit, Modifier.weight(1f), kind = ButtonKind.Soft, icon = TempoIcons.Edit, height = 40.dp)
            TempoButton(stringResource(R.string.delete), onDelete, kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 40.dp)
        }
    }
}

// ---------------------------------------------------------------------------------------------- template picker / editor

@Composable
private fun TemplatePicker(state: AppState, onDismiss: () -> Unit, onEdit: (ExamTemplate) -> Unit, onNew: () -> Unit, onPick: (ExamTemplate) -> Unit) {
    val c = Tempo.colors
    var tab by remember { mutableStateOf(0) }
    val list = state.examTemplates.filter { if (tab == 0) it.builtIn else !it.builtIn }
    TempoSheet(title = stringResource(R.string.choose_exam), onDismiss = onDismiss) {
        Segmented(listOf(0, 1), tab, { tab = it }, { if (it == 0) stringResource(R.string.ready_exams) else stringResource(R.string.my_templates) }, height = 36.dp)
        TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            if (list.isEmpty()) Text(stringResource(R.string.no_templates), Modifier.padding(14.dp), style = TempoType.body, color = c.text2)
            list.forEachIndexed { i, t ->
                if (i > 0) Divider()
                Pressable({ onPick(t) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp), pressScale = 1f) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(t.color)), contentAlignment = Alignment.Center) {
                            Text(t.short.take(4), style = TempoType.label.copy(fontSize = 12.sp), color = readableOn(Color(t.color)))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = TempoType.bodyStrong, color = c.text)
                            Text(summary(t), style = TempoType.caption, color = c.text2, maxLines = 2)
                        }
                        Pressable({ onEdit(t) }, Modifier.size(40.dp), shape = CircleShape, contentDescription = stringResource(R.string.edit)) {
                            Icon(TempoIcons.Edit, null, Modifier.size(18.dp), tint = c.text2)
                        }
                    }
                }
            }
        }
        TempoButton(stringResource(R.string.new_template), onNew, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 46.dp)
    }
}

@Composable
private fun summary(t: ExamTemplate): String {
    val parts = t.sections.joinToString(" · ") { s -> if (s.subjects.size == 1) "${s.name} ${s.subjects[0].questions}" else "${s.name} ${s.subjects.sumOf { it.questions }}" }
    val rule = if (t.penalty <= 0) stringResource(R.string.rule_none) else stringResource(R.string.rule_n, fmt(t.penalty))
    return "$parts · $rule"
}

@Composable
private fun TemplateEditor(state: AppState, actions: AppActions, t: ExamTemplate, onDone: () -> Unit) {
    val c = Tempo.colors
    var name by remember { mutableStateOf(t.name) }
    var penalty by remember { mutableStateOf(t.penalty) }
    val sections = remember { mutableStateListOf(*t.sections.toTypedArray()) }
    var confirmReset by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && sections.isNotEmpty() && sections.all { s -> s.subjects.isNotEmpty() && s.subjects.all { it.name.isNotBlank() && it.questions > 0 } }
    TempoSheet(
        title = if (t.id.isEmpty()) stringResource(R.string.new_template) else stringResource(R.string.edit_template),
        subtitle = if (t.builtIn) stringResource(R.string.builtin_template_note) else null,
        onDismiss = onDone,
        saveEnabled = valid,
        onSave = {
            actions.saveExamTemplate(t.copy(name = name.trim(), short = t.short.ifBlank { name.trim().take(4).uppercase() }, penalty = penalty, sections = sections.toList()))
            onDone()
        },
        destructiveLabel = if (t.id.isNotEmpty()) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_template_q, t.name),
        confirmText = stringResource(R.string.delete_template_text),
        onDestructive = { actions.deleteExamTemplate(t.id); onDone() },
    ) {
        TempoTextField(name, { name = it.take(40) }, stringResource(R.string.exam_name), placeholder = stringResource(R.string.exam_name_hint))
        Text(stringResource(R.string.wrong_rule), style = TempoType.caption, color = c.text2)
        ChipFlow {
            listOf(0.0, 3.0, 4.0).forEach { p ->
                Pill(if (p == 0.0) stringResource(R.string.rule_none) else stringResource(R.string.rule_n, fmt(p)), penalty == p, { penalty = p }, height = 36.dp)
            }
        }
        sections.forEachIndexed { si, sec ->
            TempoCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TempoTextField(sec.name, { v -> sections[si] = sec.copy(name = v.take(40)) }, stringResource(R.string.section_name), Modifier.weight(1f), placeholder = stringResource(R.string.section_hint))
                        Pressable({ sections.removeAt(si) }, Modifier.padding(start = 6.dp, top = 18.dp).size(40.dp), shape = CircleShape, contentDescription = stringResource(R.string.delete)) {
                            Icon(TempoIcons.Trash, null, Modifier.size(18.dp), tint = c.danger)
                        }
                    }
                    sec.subjects.forEachIndexed { ji, sub ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallField(sub.name, { v -> sections[si] = sec.copy(subjects = sec.subjects.toMutableList().also { it[ji] = sub.copy(name = v.take(30)) }) }, Modifier.weight(1f), stringResource(R.string.subject))
                            SmallField(if (sub.questions == 0) "" else "${sub.questions}", { v -> sections[si] = sec.copy(subjects = sec.subjects.toMutableList().also { it[ji] = sub.copy(questions = v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) }) }, Modifier.width(64.dp), stringResource(R.string.questions_short), numeric = true)
                            Pressable({ sections[si] = sec.copy(subjects = sec.subjects.toMutableList().also { it.removeAt(ji) }) }, Modifier.size(36.dp), shape = CircleShape) {
                                Icon(TempoIcons.Close, null, Modifier.size(16.dp), tint = c.danger)
                            }
                        }
                    }
                    TempoButton(stringResource(R.string.add_subject_test), { sections[si] = sec.copy(subjects = sec.subjects + ExamSubject("", 20)) }, kind = ButtonKind.Ghost, icon = TempoIcons.Plus, height = 36.dp)
                }
            }
        }
        TempoButton(stringResource(R.string.add_section), { sections += ExamSection("", listOf(ExamSubject("", 20))) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 44.dp)
        Text(stringResource(R.string.total_questions, sections.sumOf { s -> s.subjects.sumOf { it.questions } }), style = TempoType.caption, color = c.text2)
        if (t.builtIn) {
            TempoButton(stringResource(R.string.reset_template), { confirmReset = true }, kind = ButtonKind.Outline, height = 40.dp)
        }
    }
    if (confirmReset) {
        ConfirmDialog(stringResource(R.string.reset_template), stringResource(R.string.reset_template_text), stringResource(R.string.reset_template),
            onConfirm = { actions.resetExamTemplate(t.id); onDone() }, onDismiss = { confirmReset = false })
    }
}

@Composable
private fun SmallField(value: String, onChange: (String) -> Unit, modifier: Modifier, hint: String, numeric: Boolean = false, color: Color = Tempo.colors.text) {
    val c = Tempo.colors
    BasicTextField(
        value, onChange, modifier,
        singleLine = true,
        textStyle = TempoType.bodyStrong.copy(color = color, textAlign = if (numeric) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(c.bg).border(1.dp, c.line, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
                contentAlignment = if (numeric) Alignment.Center else Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(hint, style = TempoType.body, color = c.muted, maxLines = 1)
                inner()
            }
        },
    )
}

// ---------------------------------------------------------------------------------------------- entry

@Composable
internal fun ExamEntrySheet(state: AppState, actions: AppActions, t: ExamTemplate, existing: ExamScore?, onDone: () -> Unit) {
    val c = Tempo.colors
    val old = existing?.res().orEmpty()
    var date by remember { mutableStateOf(existing?.date?.let(LocalDate::parse) ?: state.today) }
    var pickDate by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var field by remember { mutableStateOf(existing?.field ?: t.fields.firstOrNull()) }
    var level by remember { mutableStateOf(existing?.level ?: t.levels.firstOrNull()) }
    var legacyNet by remember { mutableStateOf(existing?.takeIf { it.templateId == null }?.net?.toString().orEmpty()) }
    val cells = remember {
        mutableStateListOf(*t.sections.flatMap { s -> s.subjects.map { sub ->
            val o = old.firstOrNull { it.section == s.name && it.subject == sub.name }
            ExamResult(s.name, sub.name, sub.questions, o?.correct, o?.wrong)
        } }.toTypedArray())
    }
    val active = t.sectionsFor(field).map { it.name }.toSet()
    val shown = cells.filter { it.section in active }
    val invalid = shown.any { (it.correct ?: 0) + (it.wrong ?: 0) > it.questions }
    val total = if (t.id.isEmpty()) legacyNet.replace(',', '.').toDoubleOrNull() ?: 0.0 else shown.mapNotNull { it.net(t.penalty) }.sum()
    val est = ExamPresets.estimate(t.id.ifBlank { null }, total, level)

    TempoSheet(
        title = t.name.ifBlank { stringResource(R.string.old_entries) },
        subtitle = if (t.penalty > 0) stringResource(R.string.rule_n, fmt(t.penalty)) else stringResource(R.string.rule_none),
        onDismiss = onDone,
        saveLabel = stringResource(R.string.save_with_net, fmt(total)),
        saveEnabled = !invalid && (t.id.isEmpty() || shown.any { it.correct != null || it.wrong != null }),
        onSave = {
            actions.saveExam(
                ExamScore(
                    id = existing?.id ?: 0, date = date.toString(), net = total, note = note.trim(),
                    templateId = t.id.ifBlank { null }, title = title.trim(), field = field, level = level,
                    results = if (t.id.isEmpty()) existing?.results else encodeResults(shown),
                ),
            )
            onDone()
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TempoButton(dateMedium(date), { pickDate = !pickDate }, kind = ButtonKind.Outline, icon = TempoIcons.Calendar, height = 44.dp)
        }
        if (pickDate) RangeCalendar(date, null, onPick = { date = it; pickDate = false })
        TempoTextField(title, { title = it.take(40) }, stringResource(R.string.exam_title), placeholder = stringResource(R.string.exam_title_hint))
        if (t.fields.isNotEmpty()) {
            Text(stringResource(R.string.score_type), style = TempoType.caption, color = c.text2)
            Segmented(t.fields, field ?: t.fields.first(), { field = it }, { it }, height = 36.dp)
        }
        if (t.levels.isNotEmpty()) {
            Text(stringResource(R.string.level_for_estimate), style = TempoType.caption, color = c.text2)
            ChipFlow { t.levels.forEach { l -> Pill(l, level == l, { level = l }, height = 34.dp) } }
        }
        if (t.id.isEmpty()) {
            TempoTextField(legacyNet, { legacyNet = it.take(7) }, stringResource(R.string.net_label), keyboardType = KeyboardType.Decimal)
        }
        t.sectionsFor(field).forEach { sec ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(sec.name.uppercase(), Modifier.weight(1f), style = TempoType.overline, color = c.text2)
                Text(stringResource(R.string.col_correct) + " · " + stringResource(R.string.col_wrong) + " · NET", style = TempoType.overline, color = c.muted)
            }
            TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                sec.subjects.forEachIndexed { i, sub ->
                    if (i > 0) Divider()
                    val idx = cells.indexOfFirst { it.section == sec.name && it.subject == sub.name }
                    val r = cells[idx]
                    val over = (r.correct ?: 0) + (r.wrong ?: 0) > r.questions
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(sub.name, style = TempoType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (over) stringResource(R.string.too_many, r.questions) else stringResource(R.string.q_blank, r.questions, r.blank.coerceAtLeast(0)),
                                style = TempoType.caption, color = if (over) c.danger else c.text2,
                            )
                        }
                        SmallField(r.correct?.toString().orEmpty(), { v -> cells[idx] = r.copy(correct = v.filter(Char::isDigit).take(3).toIntOrNull()) }, Modifier.width(52.dp), "D", numeric = true, color = c.success)
                        SmallField(r.wrong?.toString().orEmpty(), { v -> cells[idx] = r.copy(wrong = v.filter(Char::isDigit).take(3).toIntOrNull()) }, Modifier.width(52.dp), "Y", numeric = true, color = c.danger)
                        Text(r.net(t.penalty)?.let { fmt(it) } ?: "–", Modifier.width(48.dp), style = TempoType.heading.copy(fontSize = 16.sp), color = c.text, textAlign = TextAlign.End)
                    }
                }
            }
        }
        TempoCard(Modifier.fillMaxWidth(), color = c.hero, border = null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val bySection = t.sectionsFor(field).mapNotNull { s -> shown.filter { it.section == s.name }.mapNotNull { it.net(t.penalty) }.takeIf { it.isNotEmpty() }?.let { "${abbrev(s.name)} ${fmt(it.sum())}" } }
                    if (bySection.size > 1) Text(bySection.joinToString(" · "), style = TempoType.caption, color = c.heroText2)
                    Text(stringResource(R.string.net_value, fmt(total)), style = TempoType.title, color = c.heroText)
                }
                if (est != null) Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.estimate), style = TempoType.caption, color = c.heroText2)
                    Text("≈ ${fmt(est)}", style = TempoType.heading, color = c.heroText)
                }
            }
        }
        Text(stringResource(R.string.untaken_note), style = TempoType.caption, color = c.text2)
        TempoTextField(note, { note = it.take(300) }, stringResource(R.string.note_label), placeholder = stringResource(R.string.exam_note_hint2), singleLine = false)
    }
}
