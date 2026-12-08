package dev.ihtiyar.tempo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

/** Visual interaction state shared by every tappable element. */
data class PressState(val pressed: Boolean, val hovered: Boolean, val focused: Boolean)

@Composable
fun rememberPressState(source: MutableInteractionSource): PressState {
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    return PressState(pressed, hovered, focused)
}

/** Background tint for the given state: hover lightens/darkens slightly, press a bit more. */
@Composable
fun stateColor(base: Color, state: PressState, overlay: Color = Tempo.colors.text): Color {
    val alpha = when {
        state.pressed -> 0.14f
        state.hovered || state.focused -> 0.07f
        else -> 0f
    }
    val target = if (alpha == 0f) base else overlay.copy(alpha = alpha).compositeOver(base.takeIf { it.alpha > 0f } ?: Color.Transparent)
    val animated by animateColorAsState(target, tween(120), label = "stateColor")
    return animated
}

/**
 * Tappable container with ripple, hover/press tint, a press "squish" and a focus ring.
 */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    color: Color = Color.Transparent,
    border: BorderStroke? = null,
    overlay: Color = Tempo.colors.text,
    enabled: Boolean = true,
    pressScale: Float = 0.97f,
    contentDescription: String? = null,
    role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val state = rememberPressState(source)
    val scale by animateFloatAsState(
        if (state.pressed && enabled) pressScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale",
    )
    val bg = stateColor(color, state, overlay)
    val focusRing = if (state.focused) BorderStroke(2.dp, Tempo.colors.accent) else border
    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(bg, shape)
            .then(if (focusRing != null) Modifier.border(focusRing, shape) else Modifier)
            .clickable(
                interactionSource = source,
                indication = ripple(color = overlay),
                enabled = enabled,
                role = role,
                onClick = onClick,
            )
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

enum class ButtonKind { Primary, Inverse, Outline, OnHeroOutline, OnHeroSolid, Soft, Ghost, Danger }

@Composable
fun TempoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    icon: ImageVector? = null,
    height: Dp = 44.dp,
    enabled: Boolean = true,
    textStyle: TextStyle = TempoType.label,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val c = Tempo.colors
    val (bg, fg, border) = when (kind) {
        ButtonKind.Primary -> Triple(c.accent, Color.White, null)
        ButtonKind.Inverse -> Triple(c.inverse, c.onInverse, null)
        ButtonKind.Outline -> Triple(c.card, c.text, BorderStroke(1.dp, c.line))
        ButtonKind.OnHeroOutline -> Triple(Color.Transparent, Color.White, BorderStroke(1.dp, c.heroBorder))
        ButtonKind.OnHeroSolid -> Triple(Color.White, Color(0xFF15171C), null)
        ButtonKind.Soft -> Triple(c.accentSoft, c.accent, null)
        ButtonKind.Ghost -> Triple(Color.Transparent, c.accent, null)
        ButtonKind.Danger -> Triple(c.danger.copy(alpha = 0.12f), c.danger, null)
    }
    val overlay = when (kind) {
        ButtonKind.Primary, ButtonKind.OnHeroOutline -> Color.White
        ButtonKind.Inverse -> c.onInverse
        ButtonKind.OnHeroSolid -> Color.Black
        else -> c.text
    }
    Pressable(
        onClick = onClick,
        modifier = modifier.height(height).widthIn(min = 44.dp),
        shape = shape,
        color = if (enabled) bg else bg.copy(alpha = 0.5f),
        border = border,
        overlay = overlay,
        enabled = enabled,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg)
            Text(text, style = textStyle, color = if (enabled) fg else fg.copy(alpha = 0.6f), maxLines = 1)
        }
    }
}

/** 44dp square icon button used in headers. */
@Composable
fun IconBox(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    tint: Color = Tempo.colors.text,
) {
    val c = Tempo.colors
    Pressable(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (filled) c.card else Color.Transparent,
        border = if (filled) BorderStroke(1.dp, c.line) else null,
        contentDescription = contentDescription,
        pressScale = 0.92f,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
    }
}

@Composable
fun TempoCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(14.dp),
    color: Color = Tempo.colors.card,
    border: Color? = Tempo.colors.line,
    radius: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(color, shape)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun TempoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onColor: Color = Tempo.colors.accent,
    width: Dp = 48.dp,
    height: Dp = 30.dp,
) {
    val c = Tempo.colors
    val source = remember { MutableInteractionSource() }
    val state = rememberPressState(source)
    val track by animateColorAsState(if (checked) onColor else c.switchOff, tween(160), label = "track")
    val knob = height - 6.dp
    val offset by animateDpAsState(if (checked) width - knob - 6.dp else 0.dp, spring(stiffness = Spring.StiffnessMedium), label = "knob")
    val knobScale by animateFloatAsState(if (state.pressed) 0.88f else if (state.hovered) 1.06f else 1f, label = "knobScale")
    Box(
        modifier
            .size(width, height)
            .clip(CircleShape)
            .background(stateColor(track, state, Color.Black), CircleShape)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = ripple(bounded = false, radius = width / 2 + 4.dp),
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { this.contentDescription = contentDescription }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = offset)
                .size(knob)
                .scale(knobScale)
                .shadow(1.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

/** iOS-like segmented control (design: grey track, selected white pill with soft shadow). */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
) {
    val c = Tempo.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.segmentBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { opt ->
            val isSel = opt == selected
            // Same look as a selected chip, so the chosen side is unmistakable (also inside sheets, whose background is c.card).
            val bg by animateColorAsState(if (isSel) c.inverse else Color.Transparent, tween(150), label = "seg")
            val fg by animateColorAsState(if (isSel) readableOn(c.inverse) else c.text2, tween(150), label = "segFg")
            Pressable(
                onClick = { onSelect(opt) },
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .then(if (isSel) Modifier.shadow(1.dp, RoundedCornerShape(10.dp)) else Modifier),
                shape = RoundedCornerShape(10.dp),
                color = bg,
                role = Role.Tab,
            ) {
                Text(label(opt), style = TempoType.label.copy(fontSize = TempoType.caption.fontSize * 1.08), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Rounded pill used for subject tabs and day selectors. */
@Composable
fun Pill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    shape: Shape = CircleShape,
    selectedColor: Color = Tempo.colors.inverse,
) {
    val c = Tempo.colors
    val bg by animateColorAsState(if (selected) selectedColor else c.card, tween(150), label = "pill")
    val onSel = readableOn(selectedColor)
    val fg by animateColorAsState(if (selected) onSel else c.text, tween(150), label = "pillFg")
    // A near-black chip on the dark theme would vanish: give it a visible outline.
    val selBorder = if (c.dark && selectedColor.luminance() < 0.08f) c.text2 else selectedColor
    Pressable(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = shape,
        color = bg,
        border = BorderStroke(if (selected && selBorder != selectedColor) 2.dp else 1.dp, if (selected) selBorder else c.line),
        overlay = if (selected) onSel else c.text,
        role = Role.Tab,
    ) {
        Text(text, Modifier.padding(horizontal = 14.dp), style = TempoType.label.copy(fontSize = TempoType.caption.fontSize * 1.08), color = fg, maxLines = 1)
    }
}

/** Black or white, whichever reads better on [bg]. */
fun readableOn(bg: Color): Color = if (bg.luminance() > 0.45f) Color(0xFF15171C) else Color.White

@Composable
fun TempoCheckbox(checked: Boolean, color: Color, modifier: Modifier = Modifier) {
    val c = Tempo.colors
    val bg by animateColorAsState(if (checked) color else Color.Transparent, tween(140), label = "cb")
    val s by animateFloatAsState(if (checked) 1f else 0.4f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "cbScale")
    Box(
        modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(2.dp, if (checked) color else c.muted, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(TempoIcons.Check, null, Modifier.size(14.dp).scale(s), tint = Color.White)
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(500), label = "progress")
    Box(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(f)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    // A little extra space above each group so sections read as separate blocks.
    Text(text.uppercase(), modifier.padding(top = 8.dp), style = TempoType.overline, color = Tempo.colors.text2)
}

@Composable
fun ColorBar(color: Color, height: Dp = 34.dp) {
    Box(
        Modifier
            .width(4.dp)
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(color),
    )
}

/** Row inside a settings-style card: title, optional subtitle, trailing slot. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = Tempo.colors
    val inner: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = TempoType.bodyStrong, color = c.text)
                if (subtitle != null) Text(subtitle, style = TempoType.caption, color = c.text2)
            }
            trailing()
        }
    }
    if (onClick != null) {
        Pressable(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp), pressScale = 1f) { inner() }
    } else {
        Box(modifier.fillMaxWidth()) { inner() }
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Tempo.colors.lineSoft),
    )
}
