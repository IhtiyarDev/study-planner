package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.ui.components.IconBox
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

/** How much room the window has: phones, small tablets / unfolded phones, and large tablets in landscape. */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

val LocalWidthClass = androidx.compose.runtime.staticCompositionLocalOf { WidthClass.COMPACT }

fun widthClassOf(width: Dp): WidthClass = when {
    width < 600.dp -> WidthClass.COMPACT
    width < 840.dp -> WidthClass.MEDIUM
    else -> WidthClass.EXPANDED
}

/** True on large screens, where screens use two panes and a side navigation rail. */
val isWide: Boolean @Composable get() = LocalWidthClass.current == WidthClass.EXPANDED

/** Scrolling page column. On phones it spans the screen; on bigger screens it stays a readable, centred column. */
@Composable
fun ScreenColumn(gap: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val max = when (LocalWidthClass.current) {
        WidthClass.COMPACT -> Dp.Unspecified
        WidthClass.MEDIUM -> 680.dp
        WidthClass.EXPANDED -> 760.dp
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .then(if (max != Dp.Unspecified) Modifier.widthIn(max = max) else Modifier)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

/**
 * Two side-by-side panes that scroll on their own on large screens; one column (left, then right) elsewhere.
 */
@Composable
fun TwoPane(
    gap: Dp = 12.dp,
    leftWeight: Float = 1f,
    rightWeight: Float = 1f,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) {
    if (!isWide) {
        ScreenColumn(gap) {
            left()
            right()
        }
        return
    }
    Row(
        Modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 1400.dp)
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.weight(leftWeight).fillMaxHeight().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = left,
        )
        Column(
            Modifier.weight(rightWeight).fillMaxHeight().verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = right,
        )
    }
}

@Composable
fun BackHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconBox(TempoIcons.Back, stringResource(R.string.back), onBack, Modifier.offset(x = (-10).dp), filled = false)
        Text(title, style = TempoType.title.copy(fontSize = 26.sp, letterSpacing = (-0.4).sp), color = Tempo.colors.text)
    }
}
