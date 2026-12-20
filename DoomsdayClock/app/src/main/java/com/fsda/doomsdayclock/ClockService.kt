package com.fsda.doomsdayclock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.IBinder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class ClockService : Service() {
    private var track: AudioTrack? = null
    private val handler by lazy { Handler(mainLooper) }
    private var started = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val p = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE)
        if (!p.getBoolean(MainActivity.KEY_CLOCK_READY, false) ||
            !p.getBoolean(MainActivity.KEY_SOUND, true)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = notification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else startForeground(NOTIFICATION_ID, notification)
        startTickLoop()
        return START_STICKY
    }

    private fun startTickLoop() {
        if (started) return
        started = true
        try {
            val rate = 22050
            val frame = ShortArray(rate) // One second: the click followed by digital silence.
            val clickLength = (rate * 0.075).toInt()
            for (i in 0 until clickLength) {
                val t = i.toDouble() / rate
                val envelope = exp(-t * 54.0)
                val click = sin(2.0 * PI * 1540.0 * t) * 0.62 +
                    sin(2.0 * PI * 410.0 * t) * 0.28 +
                    sin(2.0 * PI * 2870.0 * t) * 0.10
                val sample = (click * envelope * 24500.0).toInt().coerceIn(-32768, 32767)
                frame[i] = sample.toShort()
            }
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            val player = AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(frame.size * 2).build()
            val written = player.write(frame, 0, frame.size)
            if (written <= 0 || player.state != AudioTrack.STATE_INITIALIZED) {
                player.release()
                started = false
                return
            }
            player.setLoopPoints(0, frame.size, -1)
            track = player
            val delay = 1000L - System.currentTimeMillis() % 1000L
            handler.postDelayed({ if (started) try { track?.play() } catch (_: Exception) { } },
                delay.coerceAtLeast(20L))
        } catch (_: Exception) {
            started = false
            stopSelf()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Clock ticking", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Persistent notification for the ticking clock."
            channel.setSound(null, null)
            channel.enableVibration(false)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun notification(): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
        val b: Notification.Builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Doomsday Clock is running")
            .setContentText("The mechanical tick is active.")
            .setContentIntent(pending).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE).setPriority(Notification.PRIORITY_LOW).build()
    }

    override fun onDestroy() {
        started = false
        handler.removeCallbacksAndMessages(null)
        try { track?.pause(); track?.flush(); track?.release() } catch (_: Exception) { }
        track = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "doomsday_clock_playback"
        private const val NOTIFICATION_ID = 701
    }
}
