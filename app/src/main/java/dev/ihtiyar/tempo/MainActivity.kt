package dev.ihtiyar.tempo

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.media.RingtoneManager
import android.provider.AlarmClock
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ihtiyar.tempo.alarm.ClockAlarm
import dev.ihtiyar.tempo.alarm.ClockExporter
import dev.ihtiyar.tempo.alarm.Notifications
import dev.ihtiyar.tempo.data.plan.Period
import dev.ihtiyar.tempo.data.settings.ThemeMode
import dev.ihtiyar.tempo.ui.Host
import dev.ihtiyar.tempo.ui.MainViewModel
import dev.ihtiyar.tempo.ui.TempoRoot
import dev.ihtiyar.tempo.ui.screens.Perm
import dev.ihtiyar.tempo.ui.theme.TempoTheme
import dev.ihtiyar.tempo.ui.theme.isDark
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class MainActivity : AppCompatActivity(), Host {
    companion object {
        const val EXTRA_OPEN = "open"
    }

    private val openOverlay = androidx.compose.runtime.mutableStateOf<dev.ihtiyar.tempo.ui.Overlay?>(null)

    private fun readOpen(i: Intent?) {
        if (i?.getStringExtra(EXTRA_OPEN) == "makeup") openOverlay.value = dev.ihtiyar.tempo.ui.Overlay.MAKEUP
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readOpen(intent)
    }
    private val vm: MainViewModel by viewModels()

    /** Clock-app alarms waiting to be sent one by one (each SET_ALARM is its own activity call). */
    private val clockQueue = ArrayDeque<Intent>()
    private var clockPeriod: String? = null
    private var clockKeys: Set<String> = emptySet()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
    }
    private val settingsResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshPermissions()
    }
    private val clockResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        sendNextClockAlarm()
    }
    private val exportResult = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val ok = runCatching {
                val text = dev.ihtiyar.tempo.data.db.BackupManager.export(tempo.db)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                }
            }.isSuccess
            Toast.makeText(this@MainActivity, getString(if (ok) R.string.backup_saved else R.string.backup_failed), Toast.LENGTH_LONG).show()
        }
    }
    private val importResult = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val ok = runCatching {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                }
                dev.ihtiyar.tempo.data.db.BackupManager.import(tempo.db, text)
                tempo.scheduler.rescheduleAll()
            }.isSuccess
            Toast.makeText(this@MainActivity, getString(if (ok) R.string.backup_restored else R.string.backup_failed), Toast.LENGTH_LONG).show()
        }
    }

    override fun exportBackup() {
        runCatching { exportResult.launch("tempo-backup-${java.time.LocalDate.now()}.json") }
    }

    override fun importBackup() {
        runCatching { importResult.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }

    private val soundResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != RESULT_OK) return@registerForActivityResult
        @Suppress("DEPRECATION")
        val uri: Uri? = res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val name = uri?.let { runCatching { RingtoneManager.getRingtone(this, it)?.getTitle(this) }.getOrNull() }
        val subject = soundSubject
        if (subject == null) vm.setAlarmSound(uri?.toString(), name) else vm.setSubjectSound(subject, uri?.toString(), name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Tempo)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        readOpen(intent)
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val s = state
            val dark = isDark(s?.settings?.theme ?: ThemeMode.SYSTEM)
            TempoTheme(dark) {
                androidx.compose.animation.Crossfade(s == null, androidx.compose.ui.Modifier, androidx.compose.animation.core.tween(350), label = "load") { loading ->
                    if (loading || s == null) dev.ihtiyar.tempo.ui.components.LoadingView() else TempoRoot(s, vm, this, initialOverlay = openOverlay.value)
                }
            }
        }
        if (savedInstanceState == null) firstRunRequests()
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions()
    }

    private fun firstRunRequests() {
        lifecycleScope.launch {
            val settings = tempo.settings
            if (!settings.current().onboardingDone) {
                settings.setOnboardingDone()
                fixPermission(Perm.NOTIFICATIONS)
            }
        }
    }

    // ---- Host --------------------------------------------------------------------------------

    override val language: String
        get() = AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()

    override val versionName: String
        get() = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

    override fun setLanguage(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
        Notifications.createChannels(this)
    }

    @SuppressLint("BatteryLife")
    override fun fixPermission(p: Perm) {
        val pkg = Uri.parse("package:$packageName")
        when (p) {
            Perm.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(this)) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (!Notifications.canPost(this)) {
                open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            Perm.EXACT -> if (Build.VERSION.SDK_INT >= 31) open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
            Perm.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
            Perm.BATTERY -> open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
            Perm.AUTOSTART -> openAutostart()
            Perm.APP_DETAILS -> open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
        }
    }

    /** OEM "autostart" screens (Xiaomi, Oppo/Realme, Vivo, Huawei, Samsung, …) with a safe fallback. */
    private fun openAutostart() {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.oplus.battery", "com.oplus.startupapp.view.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"),
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
            ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
        )
        for (cn in candidates) {
            val i = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { startActivity(i) }.isSuccess) {
                Toast.makeText(this, getString(R.string.autostart_hint), Toast.LENGTH_LONG).show()
                return
            }
        }
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        Toast.makeText(this, getString(R.string.autostart_hint), Toast.LENGTH_LONG).show()
    }

    override fun openClockApp() {
        runCatching { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            .onFailure { Toast.makeText(this, getString(R.string.no_clock_app), Toast.LENGTH_LONG).show() }
    }

    /** Subject the open sound picker is choosing for; null = the general alarm sound. */
    private var soundSubject: String? = null

    override fun pickAlarmSound(current: String?, subject: String?) {
        soundSubject = subject
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.alarm_sound))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        runCatching { soundResult.launch(i) }
    }

    override fun fixAllPermissions() {
        val p = vm.state.value?.permissions ?: return
        when {
            !p.notifications -> fixPermission(Perm.NOTIFICATIONS)
            !p.exactAlarms -> fixPermission(Perm.EXACT)
            !p.fullScreen -> fixPermission(Perm.FULL_SCREEN)
            !p.batteryUnrestricted -> fixPermission(Perm.BATTERY)
        }
    }

    private fun open(intent: Intent) {
        try {
            settingsResult.launch(intent)
        } catch (_: ActivityNotFoundException) {
            runCatching { settingsResult.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }
    }

    override fun exportToClock(period: Period, alarms: List<ClockAlarm>) {
        val vibrate = vm.state.value?.settings?.vibrate ?: true
        clockQueue.clear()
        alarms.forEach { clockQueue.addLast(ClockExporter.intent(it, vibrate)) }
        clockPeriod = period.id
        clockKeys = alarms.map { it.key }.toSet()
        sendNextClockAlarm()
    }

    private fun sendNextClockAlarm() {
        val next = clockQueue.removeFirstOrNull()
        if (next == null) {
            clockPeriod?.let {
                vm.clockExported(it, clockKeys)
                Toast.makeText(this, getString(R.string.phone_alarms_done), Toast.LENGTH_LONG).show()
            }
            clockPeriod = null
            return
        }
        try {
            clockResult.launch(next)
        } catch (_: ActivityNotFoundException) {
            clockQueue.clear()
            clockPeriod = null
            Toast.makeText(this, getString(R.string.no_clock_app), Toast.LENGTH_LONG).show()
        }
    }
}
