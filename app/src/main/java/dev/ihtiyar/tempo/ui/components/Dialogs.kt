package dev.ihtiyar.tempo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.ihtiyar.tempo.ui.dayShort
import dev.ihtiyar.tempo.ui.monthYear
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Dialog in the app's own visual language (card, radius 22, Space Grotesk title, Tempo buttons). */
@Composable
fun TempoDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: (@Composable () -> Unit)? = null,
    dismiss: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = Tempo.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        AnimatedVisibility(
            shown,
            enter = fadeIn(tween(160)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.92f),
        ) {
            Column(
                Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.card)
                    .border(1.dp, c.line, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = TempoType.heading.copy(fontSize = 20.sp), color = c.text)
                    if (subtitle != null) Text(subtitle, style = TempoType.body, color = c.text2)
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
                if (confirm != null || dismiss != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        dismiss?.invoke()
                        confirm?.invoke()
                    }
                }
            }
        }
    }
}

/** Text field styled like the rest of the app (soft fill, 14 dp corners, focus ring). */
@Composable
fun TempoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
) {
    val c = Tempo.colors
    var focused by remember { mutableStateOf(false) }
    val border by animateColorAsState(
        when {
            isError -> c.danger
            focused -> c.accent
            else -> c.line
        },
        tween(150), label = "tf",
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = TempoType.caption, color = if (isError) c.danger else c.text2)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TempoType.bodyStrong.copy(color = c.text),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.bg)
                        .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = TempoType.bodyStrong, color = c.muted)
                    inner()
                }
            },
        )
    }
}

/** Time field: shows "18:00" on one line; tapping opens an hour/minute grid picker. */
@Composable
fun TimeField(label: String, value: LocalTime, onChange: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    val c = Tempo.colors
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = TempoType.caption, color = c.text2)
        Pressable(
            { open = true },
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            color = c.bg,
            border = BorderStroke(1.dp, c.line),
            pressScale = 0.97f,
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "%02d:%02d".format(value.hour, value.minute), Modifier.weight(1f),
                    style = TempoType.heading.copy(fontSize = 22.sp), color = c.text, maxLines = 1, softWrap = false,
                )
                Icon(TempoIcons.Today, null, Modifier.size(18.dp), tint = c.text2)
            }
        }
    }
    if (open) TimePickerDialog(label, value, onDismiss = { open = false }) { onChange(it); open = false }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TimePickerDialog(title: String, initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val c = Tempo.colors
    var h by remember { mutableStateOf(initial.hour) }
    var m by remember { mutableStateOf(initial.minute) }
    TempoDialog(
        title = title,
        onDismiss = onDismiss,
        dismiss = { TempoButton(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.cancel), onDismiss, kind = ButtonKind.Ghost) },
        confirm = { TempoButton(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.ok), { onPick(LocalTime.of(h, m)) }) },
    ) {
        Text(
            "%02d:%02d".format(h, m), Modifier.fillMaxWidth(),
            style = TempoType.display.copy(fontSize = 44.sp), color = c.text, textAlign = TextAlign.Center,
        )
        Text(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.hour), style = TempoType.caption, color = c.text2)
        GridPicker((0..23).toList(), h, columns = 6) { h = it }
        Text(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.minute), style = TempoType.caption, color = c.text2)
        GridPicker((0..55 step 5).toList().let { if (m % 5 != 0) (it + m).sorted() else it }, m, columns = 6) { m = it }
    }
}

@Composable
private fun GridPicker(values: List<Int>, selected: Int, columns: Int, onPick: (Int) -> Unit) {
    val c = Tempo.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        values.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { v ->
                    val sel = v == selected
                    Pressable(
                        { onPick(v) }, Modifier.weight(1f).heightIn(min = 40.dp), shape = RoundedCornerShape(10.dp),
                        color = if (sel) c.accent else c.bg, border = if (sel) null else BorderStroke(1.dp, c.line),
                        overlay = if (sel) Color.White else c.text, pressScale = 0.9f,
                    ) {
                        Text("%02d".format(v), style = TempoType.label, color = if (sel) Color.White else c.text, maxLines = 1, softWrap = false)
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Yes/no confirmation for destructive actions. */
@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    TempoDialog(
        title = title,
        subtitle = text,
        onDismiss = onDismiss,
        dismiss = { TempoButton(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.cancel), onDismiss, kind = ButtonKind.Ghost) },
        confirm = { TempoButton(confirmLabel, { onConfirm(); onDismiss() }, kind = ButtonKind.Danger, icon = TempoIcons.Trash) },
    )
}

/**
 * Bottom sheet editor in the app's style. The action row puts a destructive action on the left
 * (always confirmed) and Cancel/Save on the right.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TempoSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    saveLabel: String? = null,
    saveEnabled: Boolean = true,
    onSave: (() -> Unit)? = null,
    destructiveLabel: String? = null,
    confirmTitle: String? = null,
    confirmText: String? = null,
    onDestructive: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Tempo.colors
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirm by remember { mutableStateOf(false) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = c.card,
        contentColor = c.text,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(c.line))
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = TempoType.heading.copy(fontSize = 22.sp), color = c.text)
                if (subtitle != null) Text(subtitle, style = TempoType.body, color = c.text2)
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
            Divider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (destructiveLabel != null && onDestructive != null) {
                    TempoButton(destructiveLabel, { confirm = true }, kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 44.dp)
                }
                Box(Modifier.weight(1f))
                TempoButton(androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.cancel), onDismiss, kind = ButtonKind.Ghost, height = 44.dp)
                if (onSave != null) {
                    Box(Modifier.size(8.dp))
                    TempoButton(saveLabel ?: androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.save), onSave, enabled = saveEnabled, height = 44.dp)
                }
            }
        }
    }
    if (confirm && onDestructive != null) {
        ConfirmDialog(
            title = confirmTitle ?: destructiveLabel.orEmpty(),
            text = confirmText ?: androidx.compose.ui.res.stringResource(dev.ihtiyar.tempo.R.string.cannot_undo),
            confirmLabel = destructiveLabel.orEmpty(),
            onConfirm = onDestructive,
            onDismiss = { confirm = false },
        )
    }
}

/** Wrapping row of chips (never cut off). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

/** Month calendar with range selection, in the app's own style. */
@Composable
fun RangeCalendar(
    start: LocalDate?,
    end: LocalDate?,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    initialMonth: YearMonth = YearMonth.from(start ?: LocalDate.now()),
) {
    val c = Tempo.colors
    var month by remember { mutableStateOf(initialMonth) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Pressable({ month = month.minusMonths(1) }, Modifier.size(40.dp), shape = RoundedCornerShape(12.dp), pressScale = 0.9f) {
                Icon(TempoIcons.ChevronLeft, null, Modifier.size(18.dp), tint = c.text)
            }
            Text(monthYear(month.atDay(1)), Modifier.weight(1f), style = TempoType.label, color = c.text, textAlign = TextAlign.Center)
            Pressable({ month = month.plusMonths(1) }, Modifier.size(40.dp), shape = RoundedCornerShape(12.dp), pressScale = 0.9f) {
                Icon(TempoIcons.ChevronRight, null, Modifier.size(18.dp), tint = c.text)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { d ->
                Text(dayShort(d), Modifier.weight(1f), style = TempoType.caption, color = c.text2, textAlign = TextAlign.Center)
            }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNum = r * 7 + col - offset + 1
                    if (dayNum < 1 || dayNum > month.lengthOfMonth()) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                        continue
                    }
                    val date = month.atDay(dayNum)
                    val isEdge = date == start || date == end
                    val inRange = start != null && end != null && date > start && date < end
                    val bg by animateColorAsState(
                        when {
                            isEdge -> c.accent
                            inRange -> c.accentSoft
                            else -> Color.Transparent
                        }, tween(150), label = "day",
                    )
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                        Pressable(
                            { onPick(date) }, Modifier.fillMaxSize(), shape = RoundedCornerShape(12.dp),
                            color = bg, pressScale = 0.9f, role = Role.Button,
                            border = if (date == LocalDate.now() && !isEdge) BorderStroke(1.dp, c.accent) else null,
                        ) {
                            Text(
                                "$dayNum", style = TempoType.label,
                                color = when {
                                    isEdge -> Color.White
                                    inRange -> c.accent
                                    else -> c.text
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A row of color swatches. */
val SWATCHES = listOf(
    0xFF2B4AD6, 0xFF0E7C66, 0xFFB45309, 0xFF6D3FC0, 0xFFBE185D, 0xFF475569,
    0xFF0891B2, 0xFF15803D, 0xFFDC2626, 0xFFCA8A04, 0xFF7C3AED, 0xFF15171C,
)

@Composable
fun ColorPicker(selected: Long, onSelect: (Long) -> Unit) {
    val c = Tempo.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SWATCHES.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { col ->
                    val sel = col == selected
                    Pressable(
                        { onSelect(col) },
                        Modifier.weight(1f).aspectRatio(1f),
                        shape = CircleShape,
                        color = Color(col),
                        border = if (sel) BorderStroke(3.dp, c.text) else null,
                        pressScale = 0.85f,
                        overlay = Color.White,
                    ) {
                        if (sel) Icon(TempoIcons.Check, null, Modifier.size(18.dp), tint = Color.White)
                    }
                }
            }
        }
    }
}

/** Branded spinner: an arc in the six subject colors, rotating. */
@Composable
fun TempoSpinner(size: Dp = 48.dp, stroke: Dp = 5.dp) {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "a")
    val sweep by t.animateFloat(40f, 250f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val colors = listOf(0xFF2B4AD6, 0xFF0E7C66, 0xFFB45309, 0xFF6D3FC0, 0xFFBE185D).map { Color(it) }
    val track = Tempo.colors.track
    Canvas(Modifier.size(size)) {
        val st = Stroke(stroke.toPx(), cap = StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = st)
        val seg = sweep / colors.size
        colors.forEachIndexed { i, col -> drawArc(col, angle + i * seg, seg + 0.5f, false, style = st) }
    }
}

@Composable
fun LoadingView(text: String? = null) {
    val c = Tempo.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TempoSpinner()
        if (text != null) Text(text, Modifier.padding(top = 16.dp), style = TempoType.label, color = c.text2)
    }
}
