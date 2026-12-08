package dev.ihtiyar.tempo.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import dev.ihtiyar.tempo.tempo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking

/**
 * Foreground service that rings: plays the alarm stream in a loop, vibrates and keeps
 * the full-screen notification alive until the user acts or the ring timeout passes.
 */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRinging()
            return START_NOT_STICKY
        }
        val event = AlarmEvent.from(intent) ?: run { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(
            this, Notifications.ID_RINGING, Notifications.ringing(this, event),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        _ringing.value = event
        val settings = runBlocking { tempo.settings.current() }
        startSound(settings.soundFor(event.subject)?.let(android.net.Uri::parse), settings.soundRamp)
        if (settings.vibrate) startVibration()
        acquireWakeLock(settings.ringMinutes)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, settings.ringMinutes * 60_000L)
        // Make sure the alarm screen shows even if the full-screen intent is downgraded to heads-up.
        if (Notifications.canFullScreen(this)) {
            runCatching {
                startActivity(event.writeTo(Intent(this, AlarmActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        return START_NOT_STICKY
    }

    private fun startSound(custom: android.net.Uri?, ramp: Boolean) {
        stopSound()
        val fallback = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        fun play(uri: android.net.Uri) = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            setDataSource(this@AlarmService, uri)
            isLooping = true
            prepare()
            if (ramp) setVolume(0.1f, 0.1f)
            start()
        }
        player = custom?.let { runCatching { play(it) }.getOrNull() } ?: runCatching { play(fallback) }.getOrNull()
        if (ramp) {
            var step = 1
            val ramper = object : Runnable {
                override fun run() {
                    val p = player ?: return
                    val v = (0.1f + step * 0.06f).coerceAtMost(1f)
                    runCatching { p.setVolume(v, v) }
                    step++
                    if (v < 1f) handler.postDelayed(this, 2_000)
                }
            }
            handler.postDelayed(ramper, 2_000)
        }
    }

    private fun startVibration() {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = v
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0))
    }

    private fun acquireWakeLock(minutes: Int) {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tempo:alarm")
            .apply { acquire(minutes * 60_000L + 5_000L) }
    }

    private fun stopSound() {
        player?.runCatching { stop(); release() }
        player = null
    }

    private fun stopRinging() {
        handler.removeCallbacksAndMessages(null)
        stopSound()
        vibrator?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        _ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        stopSound()
        vibrator?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        _ringing.value = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_RING = "dev.ihtiyar.tempo.RING"
        const val ACTION_STOP = "dev.ihtiyar.tempo.STOP"

        private val _ringing = MutableStateFlow<AlarmEvent?>(null)
        val ringing: StateFlow<AlarmEvent?> = _ringing

        fun stop(context: Context) {
            if (_ringing.value == null) return
            context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_STOP))
        }
    }
}
