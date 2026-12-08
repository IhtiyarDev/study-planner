package dev.ihtiyar.tempo.alarm

import dev.ihtiyar.tempo.ui.subjectColor
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.ihtiyar.tempo.MainActivity
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.BlockStatus
import dev.ihtiyar.tempo.data.plan.Block
import dev.ihtiyar.tempo.tempo
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCheckbox
import dev.ihtiyar.tempo.ui.durationLabel
import dev.ihtiyar.tempo.ui.hm
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.SpaceGrotesk
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoTheme
import dev.ihtiyar.tempo.ui.theme.TempoType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Full-screen ringing alarm shown over the lock screen. */
class AlarmActivity : AppCompatActivity() {
    private var event: AlarmEvent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        event = AlarmEvent.from(intent) ?: AlarmService.ringing.value
        val e = event ?: run { finish(); return }
        setContent { AlarmContent(e) }
        // Close automatically when the ring times out or is handled from the notification.
        lifecycleScope.launch {
            AlarmService.ringing.drop(1).first { it == null }
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AlarmEvent.from(intent)?.let { recreate() }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun act(block: suspend () -> Unit, openApp: Boolean) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { block() }
            if (openApp) {
                val km = getSystemService(KeyguardManager::class.java)
                if (Build.VERSION.SDK_INT >= 26 && km.isKeyguardLocked) {
                    km.requestDismissKeyguard(this@AlarmActivity, null)
                }
                startActivity(Intent(this@AlarmActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            finish()
        }
    }

    @Composable
    private fun AlarmContent(e: AlarmEvent) {
        val prev by produceState<Pair<Block, BlockStatus?>?>(null) {
            value = withContext(Dispatchers.IO) {
                val b = if (e.slotIndex < 0 || e.type == AlarmType.END_RING) null else tempo.schedule().blocksOn(e.date).lastOrNull { it.start < e.start && it.slotIndex != e.slotIndex }
                b?.let { it to tempo.db.dao().blockLog(it.key)?.status }
            }
        }
        var prevDone by remember { mutableStateOf(true) }
        LaunchedEffect(prev) { prev?.let { prevDone = it.second == null || it.second == BlockStatus.DONE || it.second == BlockStatus.STARTED } }
        val markPrev = prev != null && prevDone && prev?.second != BlockStatus.DONE
        val period = tempo.plan.periodFor(e.date)
        val week = period?.let { tempo.plan.weekIndex(it, e.date) } ?: 0

        val snoozeMin by produceState(5) { value = tempo.settings.current().snoozeMinutes }
        val sch by produceState<dev.ihtiyar.tempo.data.plan.Schedule?>(null) { value = withContext(Dispatchers.IO) { tempo.schedule() } }
        val match = sch?.matchTopic(e.subject, e.topic)
        androidx.compose.runtime.CompositionLocalProvider(dev.ihtiyar.tempo.ui.LocalSchedule provides sch) {
        AlarmScreen(
            e = e,
            week = week,
            detail = match?.let { (cat, item) -> listOf(item.name, cat, item.details).filter { it.isNotBlank() }.distinct().joinToString(" · ") },
            prev = prev?.first,
            prevChecked = prevDone,
            onTogglePrev = { prevDone = !prevDone },
            onStart = {
                if (e.type == AlarmType.END_RING) act({ AlarmActions.finish(this, e) }, openApp = false)
                else act({ AlarmActions.begin(this, e, markPrev) }, openApp = true)
            },
            onSnooze = { act({ AlarmActions.snooze(this, e, markPrev) }, openApp = false) },
            onSkip = { act({ AlarmActions.skip(this, e, markPrev) }, openApp = false) },
            snoozeMinutes = snoozeMin,
        )
        }
    }
}

@Composable
fun AlarmScreen(
    e: AlarmEvent,
    week: Int,
    detail: String?,
    prev: Block?,
    prevChecked: Boolean,
    onTogglePrev: () -> Unit,
    onStart: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit,
    snoozeMinutes: Int = 5,
) {
    TempoTheme(dark = true) {
        val c = Tempo.colors
        val color = subjectColor(e.subject)
        val ending = e.type == AlarmType.END_RING
        val minutes = ChronoUnit.MINUTES.between(e.start, e.end).toInt().let { if (it <= 0) it + 24 * 60 else it }
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF15171C))
                .safeDrawingPadding()
                // Tablets / landscape: keep the alarm a centred, phone-sized column.
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 600.dp)
                .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(color), contentAlignment = Alignment.Center) {
                    Icon(TempoIcons.Bell, null, Modifier.size(30.dp), tint = Color.White)
                }
                Text(
                    (if (e.type == AlarmType.SNOOZE) LocalTime.now() else if (ending) e.end else e.start).hm(),
                    Modifier.padding(top = 14.dp),
                    style = TempoType.display.copy(fontFamily = SpaceGrotesk, fontSize = 72.sp, letterSpacing = (-2).sp, fontWeight = FontWeight.SemiBold, lineHeight = 72.sp),
                    color = Color.White,
                )
                Text(stringResource(if (ending) R.string.notif_end_title else R.string.alarm_starting, subjectLabel(e.subject)), style = TempoType.heading.copy(fontSize = 20.sp, fontFamily = TempoType.body.fontFamily), color = Color.White)
                Text("${e.start.hm()} – ${e.end.hm()} · ${durationLabel(minutes, compact = false)}", style = TempoType.body, color = c.heroText2)
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF22252D))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.todays_topic_week, week + 1).uppercase(), style = TempoType.overline.copy(letterSpacing = 0.8.sp), color = color)
                Text(e.topic, style = TempoType.title.copy(fontSize = 24.sp), color = Color.White)
                if (!detail.isNullOrBlank()) Text(detail, style = TempoType.body.copy(lineHeight = 20.sp), color = c.heroText2)
            }

            if (prev != null) {
                Pressable(
                    onClick = onTogglePrev, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF22252D), border = BorderStroke(1.dp, Color(0xFF33363F)), overlay = Color.White,
                    role = Role.Checkbox, pressScale = 0.99f,
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TempoCheckbox(prevChecked, color)
                        Text(
                            buildAnnotatedString {
                                append(stringResource(R.string.prev_block_done) + " ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${subjectLabel(prev.subject)} — ${prev.topic}") }
                            },
                            Modifier.weight(1f), style = TempoType.body, color = Color.White,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TempoButton(
                    stringResource(if (ending) R.string.action_done else R.string.alarm_start), onStart, Modifier.fillMaxWidth(), kind = ButtonKind.OnHeroSolid,
                    height = 58.dp, shape = RoundedCornerShape(18.dp), textStyle = TempoType.label.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!ending) TempoButton(stringResource(R.string.alarm_snooze, snoozeMinutes), onSnooze, Modifier.weight(1f), kind = ButtonKind.OnHeroOutline, height = 52.dp, shape = RoundedCornerShape(16.dp), textStyle = TempoType.label.copy(fontSize = 15.sp))
                    TempoButton(stringResource(if (ending) R.string.action_not_done else R.string.alarm_skip), onSkip, Modifier.weight(1f), kind = ButtonKind.OnHeroOutline, height = 52.dp, shape = RoundedCornerShape(16.dp), textStyle = TempoType.label.copy(fontSize = 15.sp))
                }
                if (!ending) Text(stringResource(R.string.snooze_note), Modifier.fillMaxWidth(), style = TempoType.caption.copy(fontWeight = FontWeight.Normal), color = Color(0xFF9AA0AE), textAlign = TextAlign.Center)
            }
        }
    }
}
