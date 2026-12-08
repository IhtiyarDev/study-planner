package dev.ihtiyar.tempo.data.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val alarmsEnabled: Boolean = true,
    /** Subjects whose ringing alarms are off. */
    val mutedSubjects: Set<String> = emptySet(),
    /** Notification at the end of a block. */
    val endAlarm: Boolean = true,
    val sundayQuiet: Boolean = true,
    val longBreakMode: Boolean = false,
    /** ISO dates; null → plan defaults. */
    val longBreakStart: String? = null,
    val longBreakEnd: String? = null,
    val vibrate: Boolean = true,
    val ringMinutes: Int = 5,
    val onboardingDone: Boolean = false,
    /** Period id for which alarms were last exported to the phone's Clock app. */
    val clockExportedPeriod: String? = null,
    /** Keys ([ClockAlarm.key]) of the alarms Tempo last put into the Clock app; empty = none. */
    val clockExportedKeys: Set<String> = emptySet(),
    /** Use the bundled Dec 2026 – Jan 2029 plan; off = only the user's own weekly blocks. */
    val usePresetPlan: Boolean = true,
    /** Content URI of the alarm sound; null = system default alarm. */
    val alarmSound: String? = null,
    val alarmSoundName: String? = null,
    /** Fade the alarm in over ~30 s. */
    val soundRamp: Boolean = true,
    val snoozeMinutes: Int = 5,
    /** Heads-up notifications before every block, in minutes (any of 5,10,15,20,30,45,60). */
    val preAlerts: Set<Int> = setOf(5),
    /** Per-subject override of [preAlerts]; an empty set means "no heads-up" for that subject. */
    val subjectAlerts: Map<String, Set<Int>> = emptyMap(),
    /** Master switch for the block notifications (heads-ups and block end). */
    val notificationsEnabled: Boolean = true,
    /** Subjects whose block notifications are off. */
    val notifyMutedSubjects: Set<String> = emptySet(),
    /** Ringing alarms per block, in minutes before its start; 0 = at the start (any of [ALARM_LEAD_CHOICES]). */
    val alarmLeads: Set<Int> = setOf(0),
    /** Per-subject override of [alarmLeads]. */
    val subjectAlarmLeads: Map<String, Set<Int>> = emptyMap(),
    /** Ring at the end of a block too (instead of the plain end notification). */
    val endRing: Boolean = false,
    /** Per-subject override of [endRing]. */
    val subjectEndRing: Map<String, Boolean> = emptyMap(),
    /** Per-subject alarm sound; a missing subject uses [alarmSound]. */
    val subjectSounds: Map<String, SubjectSound> = emptyMap(),
    val eveningSummary: Boolean = true,
    val summaryTime: String = "21:00",
    val breakReminder: Boolean = true,
    val makeupDayEnabled: Boolean = false,
    /** ISO weekday 1..7 */
    val makeupDay: Int = 7,
    val makeupStart: String = "14:00",
    val makeupEnd: String = "17:00",
    val planOffsetDays: Long = 0,
    /** Fresh install: show the "sample plan / start empty" choice. */
    val onboardingNeeded: Boolean = false,
) {
    fun alertsFor(subject: String): Set<Int> = subjectAlerts[subject] ?: preAlerts
    fun alarmLeadsFor(subject: String): Set<Int> = subjectAlarmLeads[subject] ?: alarmLeads
    fun endRingFor(subject: String): Boolean = subjectEndRing[subject] ?: endRing
    fun soundFor(subject: String): String? = subjectSounds[subject]?.uri ?: alarmSound
}

data class SubjectSound(val uri: String, val name: String)

val PRE_ALERT_CHOICES = listOf(5, 10, 15, 20, 30, 45, 60)
val ALARM_LEAD_CHOICES = listOf(0, 5, 10, 15, 30, 60)

private fun parseSubjectFlags(raw: Set<String>?): Map<String, Boolean> = raw.orEmpty().mapNotNull { e ->
    val i = e.lastIndexOf('=')
    if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1) == "1")
}.toMap()

private fun parseSubjectSounds(raw: Set<String>?): Map<String, SubjectSound> = raw.orEmpty().mapNotNull { e ->
    val p = e.split('\t')
    if (p.size < 3 || p[0].isEmpty() || p[1].isEmpty()) null else p[0] to SubjectSound(p[1], p[2])
}.toMap()

private fun parseSubjectAlerts(raw: Set<String>?): Map<String, Set<Int>> = raw.orEmpty().mapNotNull { e ->
    val i = e.indexOf('=')
    if (i <= 0) null else e.substring(0, i) to e.substring(i + 1).split(',').mapNotNull { it.toIntOrNull() }.toSet()
}.toMap()

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val alarms = booleanPreferencesKey("alarms_enabled")
        val muted = stringSetPreferencesKey("muted_subjects")
        val end = booleanPreferencesKey("end_alarm")
        val sunday = booleanPreferencesKey("sunday_quiet")
        val longBreak = booleanPreferencesKey("long_break_mode")
        val milStart = stringPreferencesKey("long_break_start")
        val milEnd = stringPreferencesKey("long_break_end")
        val vibrate = booleanPreferencesKey("vibrate")
        val ring = intPreferencesKey("ring_minutes")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val clockExport = stringPreferencesKey("clock_export_period")
        val clockKeys = stringSetPreferencesKey("clock_export_keys")
        val preset = booleanPreferencesKey("use_preset")
        val sound = stringPreferencesKey("alarm_sound")
        val soundName = stringPreferencesKey("alarm_sound_name")
        val ramp = booleanPreferencesKey("sound_ramp")
        val snooze = intPreferencesKey("snooze_minutes")
        val preAlerts = stringSetPreferencesKey("pre_alerts")
        val subjectAlerts = stringSetPreferencesKey("subject_alerts")
        val notify = booleanPreferencesKey("notifications_enabled")
        val notifyMuted = stringSetPreferencesKey("notify_muted_subjects")
        val alarmLeads = stringSetPreferencesKey("alarm_leads")
        val subjectAlarmLeads = stringSetPreferencesKey("subject_alarm_leads")
        val endRing = booleanPreferencesKey("end_ring")
        val subjectEndRing = stringSetPreferencesKey("subject_end_ring")
        val subjectSounds = stringSetPreferencesKey("subject_sounds")
        val summary = booleanPreferencesKey("evening_summary")
        val summaryTime = stringPreferencesKey("summary_time")
        val breakReminder = booleanPreferencesKey("break_reminder")
        val mkOn = booleanPreferencesKey("makeup_day_on")
        val mkDay = intPreferencesKey("makeup_day")
        val mkStart = stringPreferencesKey("makeup_start")
        val mkEnd = stringPreferencesKey("makeup_end")
        val offset = androidx.datastore.preferences.core.longPreferencesKey("plan_offset")
        val onboard = booleanPreferencesKey("onboarding_needed")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings() = AppSettings(
        theme = this[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        alarmsEnabled = this[K.alarms] ?: true,
        mutedSubjects = this[K.muted] ?: emptySet(),
        endAlarm = this[K.end] ?: true,
        sundayQuiet = this[K.sunday] ?: true,
        longBreakMode = this[K.longBreak] ?: false,
        longBreakStart = this[K.milStart],
        longBreakEnd = this[K.milEnd],
        vibrate = this[K.vibrate] ?: true,
        ringMinutes = this[K.ring] ?: 5,
        onboardingDone = this[K.onboarding] ?: false,
        clockExportedPeriod = this[K.clockExport],
        clockExportedKeys = this[K.clockKeys] ?: emptySet(),
        usePresetPlan = this[K.preset] ?: true,
        alarmSound = this[K.sound],
        alarmSoundName = this[K.soundName],
        soundRamp = this[K.ramp] ?: true,
        snoozeMinutes = this[K.snooze] ?: 5,
        preAlerts = this[K.preAlerts]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: setOf(5),
        subjectAlerts = parseSubjectAlerts(this[K.subjectAlerts]),
        notificationsEnabled = this[K.notify] ?: true,
        notifyMutedSubjects = this[K.notifyMuted] ?: emptySet(),
        alarmLeads = this[K.alarmLeads]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: setOf(0),
        subjectAlarmLeads = parseSubjectAlerts(this[K.subjectAlarmLeads]),
        endRing = this[K.endRing] ?: false,
        subjectEndRing = parseSubjectFlags(this[K.subjectEndRing]),
        subjectSounds = parseSubjectSounds(this[K.subjectSounds]),
        eveningSummary = this[K.summary] ?: true,
        summaryTime = this[K.summaryTime] ?: "21:00",
        breakReminder = this[K.breakReminder] ?: true,
        makeupDayEnabled = this[K.mkOn] ?: false,
        makeupDay = this[K.mkDay] ?: 7,
        makeupStart = this[K.mkStart] ?: "14:00",
        makeupEnd = this[K.mkEnd] ?: "17:00",
        planOffsetDays = this[K.offset] ?: 0L,
        onboardingNeeded = this[K.onboard] ?: false,
    )

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    suspend fun setTheme(mode: ThemeMode) = edit { it[K.theme] = mode.name }
    suspend fun setAlarmsEnabled(on: Boolean) = edit { it[K.alarms] = on }
    suspend fun setSubjectMuted(subject: String, muted: Boolean) = edit {
        val cur = it[K.muted] ?: emptySet()
        it[K.muted] = if (muted) cur + subject else cur - subject
    }
    suspend fun setEndAlarm(on: Boolean) = edit { it[K.end] = on }
    suspend fun setSundayQuiet(on: Boolean) = edit { it[K.sunday] = on }
    suspend fun setLongBreakMode(on: Boolean) = edit { it[K.longBreak] = on }
    suspend fun setLongBreakRange(start: String, end: String) = edit {
        it[K.milStart] = start
        it[K.milEnd] = end
    }
    suspend fun setVibrate(on: Boolean) = edit { it[K.vibrate] = on }
    suspend fun setRingMinutes(m: Int) = edit { it[K.ring] = m }
    suspend fun setOnboardingDone() = edit { it[K.onboarding] = true }
    suspend fun setClockExported(periodId: String?, keys: Set<String> = emptySet()) = edit {
        if (periodId == null) it.remove(K.clockExport) else it[K.clockExport] = periodId
        if (periodId == null || keys.isEmpty()) it.remove(K.clockKeys) else it[K.clockKeys] = keys
    }
    suspend fun setUsePreset(on: Boolean) = edit { it[K.preset] = on }
    suspend fun setSoundRamp(on: Boolean) = edit { it[K.ramp] = on }
    suspend fun setSnoozeMinutes(m: Int) = edit { it[K.snooze] = m }
    suspend fun setPreAlerts(v: Set<Int>) = edit { it[K.preAlerts] = v.map(Int::toString).toSet() }
    suspend fun setSubjectAlerts(subject: String, v: Set<Int>?) = edit {
        val cur = parseSubjectAlerts(it[K.subjectAlerts]).toMutableMap()
        if (v == null) cur.remove(subject) else cur[subject] = v
        it[K.subjectAlerts] = cur.map { (k, set) -> "$k=" + set.sorted().joinToString(",") }.toSet()
    }
    suspend fun setNotificationsEnabled(on: Boolean) = edit { it[K.notify] = on }
    suspend fun setSubjectNotifyMuted(subject: String, muted: Boolean) = edit {
        val cur = it[K.notifyMuted] ?: emptySet()
        it[K.notifyMuted] = if (muted) cur + subject else cur - subject
    }
    suspend fun setAlarmLeads(v: Set<Int>) = edit { it[K.alarmLeads] = v.map(Int::toString).toSet() }
    suspend fun setEndRing(on: Boolean) = edit { it[K.endRing] = on }

    /** A subject's own alarm setup; null [leads] / [endRing] follow the general setting. */
    suspend fun setSubjectAlarm(subject: String, muted: Boolean, leads: Set<Int>?, endRing: Boolean?) = edit {
        val m = it[K.muted] ?: emptySet()
        it[K.muted] = if (muted) m + subject else m - subject
        val l = parseSubjectAlerts(it[K.subjectAlarmLeads]).toMutableMap()
        if (leads == null) l.remove(subject) else l[subject] = leads
        it[K.subjectAlarmLeads] = l.map { (k, set) -> "$k=" + set.sorted().joinToString(",") }.toSet()
        val e = parseSubjectFlags(it[K.subjectEndRing]).toMutableMap()
        if (endRing == null) e.remove(subject) else e[subject] = endRing
        it[K.subjectEndRing] = e.map { (k, on) -> "$k=" + if (on) "1" else "0" }.toSet()
    }

    suspend fun setSubjectSound(subject: String, uri: String?, name: String?) = edit {
        val cur = parseSubjectSounds(it[K.subjectSounds]).toMutableMap()
        if (uri == null) cur.remove(subject) else cur[subject] = SubjectSound(uri, name.orEmpty().replace('\t', ' '))
        it[K.subjectSounds] = cur.map { (k, s) -> "$k\t${s.uri}\t${s.name}" }.toSet()
    }
    suspend fun setEveningSummary(on: Boolean, time: String? = null) = edit {
        it[K.summary] = on
        if (time != null) it[K.summaryTime] = time
    }
    suspend fun setBreakReminder(on: Boolean) = edit { it[K.breakReminder] = on }
    suspend fun setPlanOffset(days: Long) = edit { it[K.offset] = days }
    suspend fun setOnboardingNeeded(v: Boolean) = edit { it[K.onboard] = v }
    suspend fun setMakeupDay(on: Boolean, day: Int, start: String, end: String) = edit {
        it[K.mkOn] = on; it[K.mkDay] = day; it[K.mkStart] = start; it[K.mkEnd] = end
    }
    suspend fun setAlarmSound(uri: String?, name: String?) = edit {
        if (uri == null) { it.remove(K.sound); it.remove(K.soundName) } else { it[K.sound] = uri; it[K.soundName] = name ?: "" }
    }
}
