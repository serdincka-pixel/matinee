package com.tcltv.sahne.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tcltv.sahne.R
import com.tcltv.sahne.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the TV's screensaver from starting while music plays, then puts the setting back when the music stops.
 * Some TVs (TCL's Memory Shrinker, for one) close a music app shortly after the screensaver puts it in the background;
 * with the screensaver paused the app simply keeps playing. Needs the secure-settings grant that Automatic ADB gives.
 */
object ScreensaverGuard {

    fun canWrite(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Starts or stops the helper to match the setting; a no-op when the setting is on but the grant is missing. */
    fun sync(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        val intent = Intent(app, ScreensaverGuardService::class.java)
        if (enabled && canWrite(app)) {
            runCatching { ContextCompat.startForegroundService(app, intent) }
                .onFailure { Log.w(TAG, "couldn't start the screensaver guard: ${it.message}") }
        } else {
            app.stopService(intent)
        }
    }

    private const val TAG = "ScreensaverGuard"
}

/** Polls whether music is playing and temporarily drops `screensaver_enabled` to 0 while it is. */
class ScreensaverGuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audio: AudioManager
    private lateinit var prefs: SharedPreferences
    private var lastMusic: Boolean? = null

    private val tick = object : Runnable {
        override fun run() {
            runCatching { poll() }.onFailure { Log.w(TAG, "check failed", it) }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        handler.post(tick)
        // Stop as soon as the setting is turned off.
        scope.launch {
            SettingsStore(applicationContext).settings
                .map { it.screensaverMusicGuard }
                .distinctUntilChanged()
                .collect { enabled -> if (!enabled) stopSelf() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun poll() {
        if (!ScreensaverGuard.canWrite(this)) {
            stopSelf()
            return
        }
        val music = audio.isMusicActive
        if (lastMusic == music) return
        lastMusic = music
        if (music) {
            if (!prefs.getBoolean(KEY_ACTIVE, false)) {
                val original = readScreensaverEnabled()
                prefs.edit().putBoolean(KEY_ACTIVE, true).putInt(KEY_ORIGINAL, original).commit()
                setScreensaverEnabled(0)
                Log.i(TAG, "music playing: screensaver paused (was $original)")
            } else {
                // Something turned it back on while the music kept playing; keep it paused.
                setScreensaverEnabled(0)
            }
        } else {
            restore()
        }
    }

    private fun restore() {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return
        val original = prefs.getInt(KEY_ORIGINAL, 1)
        setScreensaverEnabled(original)
        prefs.edit().remove(KEY_ACTIVE).remove(KEY_ORIGINAL).apply()
        Log.i(TAG, "music stopped: screensaver restored ($original)")
    }

    private fun readScreensaverEnabled(): Int = try {
        Settings.Secure.getInt(contentResolver, KEY_SCREENSAVER, 1)
    } catch (e: SecurityException) {
        1
    } catch (e: IllegalArgumentException) {
        1
    }

    private fun setScreensaverEnabled(value: Int) {
        try {
            Settings.Secure.putInt(contentResolver, KEY_SCREENSAVER, value)
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot change the screensaver setting: ${e.message}")
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "cannot change the screensaver setting: ${e.message}")
        }
    }

    private fun buildNotification(): android.app.Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.screensaver_guard_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    setSound(null, null)
                },
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(getString(R.string.screensaver_guard_title))
            .setContentText(getString(R.string.screensaver_guard_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        restore()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val TAG = "ScreensaverGuard"
        const val CHANNEL_ID = "screensaver_guard"
        const val NOTIFICATION_ID = 4_102
        const val POLL_MS = 5_000L
        const val PREFS = "screensaver_guard"
        const val KEY_ACTIVE = "active"
        const val KEY_ORIGINAL = "original"
        const val KEY_SCREENSAVER = "screensaver_enabled"
    }
}

/** Brings the helper back after a restart or an update, if the user left it on and Automatic ADB is still granted. */
class ScreensaverGuardBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val app = context.applicationContext
        if (!ScreensaverGuard.canWrite(app)) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val enabled = withTimeoutOrNull(SETTINGS_WAIT_MS) {
                    SettingsStore(app).settings.map { it.screensaverMusicGuard }.first()
                } ?: false
                if (enabled) ScreensaverGuard.sync(app, true)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val SETTINGS_WAIT_MS = 5_000L
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
