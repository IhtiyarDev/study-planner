package dev.ihtiyar.tempo.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.ihtiyar.tempo.MainActivity
import dev.ihtiyar.tempo.R
import java.time.format.DateTimeFormatter

object Notifications {
    const val CH_ALARM = "alarm_v1"
    const val CH_REMINDER = "reminder_v1"
    const val CH_QUIET = "quiet_v1"
    const val ID_RINGING = 42
    private const val ID_REMINDER = 43
    private const val ID_SUMMARY = 30
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val c = localized(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, c.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.channel_alarm_desc)
                setSound(null, null) // AlarmService plays the alarm stream itself
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, c.getString(R.string.channel_reminder), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.channel_reminder_desc)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build(),
                )
                enableVibration(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_QUIET, c.getString(R.string.channel_quiet), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    /** Context that honours the in-app language even outside an activity. */
    fun localized(ctx: Context): Context {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return ctx
        val cfg = Configuration(ctx.resources.configuration)
        cfg.setLocale(locales[0])
        return ctx.createConfigurationContext(cfg)
    }

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canFullScreen(ctx: Context) = Build.VERSION.SDK_INT < 34 ||
        ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun subjectName(ctx: Context, id: String): String = (ctx.applicationContext as dev.ihtiyar.tempo.TempoApp).subjectName(ctx, id)

    fun subjectRes(id: String) = when (id) {
        "kpss" -> R.string.subject_kpss
        "english" -> R.string.subject_english
        "modeling" -> R.string.subject_modeling
        "project" -> R.string.subject_project
        else -> R.string.subject_review
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun action(ctx: Context, action: String, e: AlarmEvent, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, e.writeTo(Intent(ctx, AlarmReceiver::class.java).setAction(action)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun ringing(ctx: Context, e: AlarmEvent): Notification {
        val c = localized(ctx)
        val full = PendingIntent.getActivity(
            ctx, 2, e.writeTo(Intent(ctx, AlarmActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val subject = subjectName(c, e.subject)
        val ending = e.type == AlarmType.END_RING
        val b = NotificationCompat.Builder(ctx, CH_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(c.getString(if (ending) R.string.notif_end_title else R.string.alarm_starting, subject))
            .setContentText("${e.start.format(HM)}–${e.end.format(HM)} · ${e.topic}")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
        if (ending) {
            b.addAction(0, c.getString(R.string.action_done), action(ctx, AlarmReceiver.ACTION_DONE, e, 13))
            b.addAction(0, c.getString(R.string.action_not_done), action(ctx, AlarmReceiver.ACTION_SKIP, e, 12))
        } else {
            b.addAction(0, c.getString(R.string.alarm_start), action(ctx, AlarmReceiver.ACTION_BEGIN, e, 10))
            b.addAction(0, c.getString(R.string.alarm_snooze, kotlinx.coroutines.runBlocking { (ctx.applicationContext as dev.ihtiyar.tempo.TempoApp).settings.current().snoozeMinutes }), action(ctx, AlarmReceiver.ACTION_SNOOZE, e, 11))
            b.addAction(0, c.getString(R.string.alarm_skip), action(ctx, AlarmReceiver.ACTION_SKIP, e, 12))
        }
        return b.build()
    }

    @SuppressLint("MissingPermission")
    fun reminder(ctx: Context, e: AlarmEvent) {
        if (!canPost(ctx)) return
        val c = localized(ctx)
        val subject = subjectName(c, e.subject)
        val (title, text, channel) = when (e.type) {
            AlarmType.PRE -> Triple(
                c.getString(R.string.notif_pre_title, subject, e.start.format(HM)), e.topic, CH_REMINDER,
            )
            AlarmType.END -> Triple(
                c.getString(R.string.notif_end_title, subject), c.getString(R.string.notif_end_text, e.topic), CH_REMINDER,
            )
            else -> Triple(c.getString(R.string.notif_sunday_title), c.getString(R.string.notif_sunday_text, e.topic), CH_QUIET)
        }
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(ctx))
        // Request codes are per block, so an older notification's buttons keep pointing at their own block.
        val code = 2000 + (e.slotIndex.coerceAtLeast(0) % 5000) * 4
        when (e.type) {
            AlarmType.PRE -> {
                b.addAction(0, c.getString(R.string.start_now), action(ctx, AlarmReceiver.ACTION_BEGIN, e, code))
                b.addAction(0, c.getString(R.string.alarm_skip), action(ctx, AlarmReceiver.ACTION_SKIP, e, code + 1))
            }
            AlarmType.END -> {
                b.addAction(0, c.getString(R.string.action_done), action(ctx, AlarmReceiver.ACTION_DONE, e, code + 2))
                b.addAction(0, c.getString(R.string.action_not_done), action(ctx, AlarmReceiver.ACTION_SKIP, e, code + 3))
            }
            else -> Unit
        }
        NotificationManagerCompat.from(ctx).notify(ID_REMINDER + e.slotIndex.coerceAtLeast(0), b.build())
    }

    /** Evening digest: only posted when something is waiting for a decision. */
    @SuppressLint("MissingPermission")
    suspend fun summary(ctx: Context) {
        if (!canPost(ctx)) return
        val app = ctx.applicationContext as dev.ihtiyar.tempo.TempoApp
        val data = app.makeupData()
        val pending = data.pending
        if (pending.isEmpty()) return
        val c = localized(ctx)
        val today = java.time.LocalDate.now()
        val missedToday = pending.count { it.source.date == today }
        val oldest = pending.minOf { it.source.date }
        val days = java.time.temporal.ChronoUnit.DAYS.between(oldest, today).toInt()
        val open = PendingIntent.getActivity(
            ctx, 3, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "makeup")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (missedToday > 0) c.getString(R.string.summary_title_today, missedToday) else c.getString(R.string.summary_title, pending.size)
        val n = NotificationCompat.Builder(ctx, CH_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(c.getString(R.string.summary_text, pending.size, days))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, c.getString(R.string.open_list), open)
            .addAction(
                0, c.getString(R.string.plan_all_tomorrow),
                PendingIntent.getBroadcast(
                    ctx, 4, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_PLAN_ALL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_SUMMARY, n)
    }

    @SuppressLint("MissingPermission")
    suspend fun breakReturn(ctx: Context, e: AlarmEvent) {
        if (!canPost(ctx)) return
        val app = ctx.applicationContext as dev.ihtiyar.tempo.TempoApp
        val first = app.schedule().blocksOn(e.date).firstOrNull()
        val c = localized(ctx)
        val text = first?.let { "${subjectName(c, it.subject)} ${it.start.format(HM)} · ${it.topic}" } ?: ""
        NotificationManagerCompat.from(ctx).notify(
            ID_SUMMARY + 1,
            NotificationCompat.Builder(ctx, CH_REMINDER)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.break_return_title, e.topic))
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openApp(ctx))
                .build(),
        )
    }

    fun cancelSummary(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_SUMMARY)

    fun cancelReminder(ctx: Context, slot: Int) =
        NotificationManagerCompat.from(ctx).cancel(ID_REMINDER + slot.coerceAtLeast(0))
}
