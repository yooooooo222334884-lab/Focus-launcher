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
    private val handler by lazy { Handler(mainLooper) }
    private var normalTrack: AudioTrack? = null
    private var hourlyTrack: AudioTrack? = null
    private var started = false
    private var lastTimerSecond: Long? = null

    private val tickLoop = object : Runnable {
        override fun run() {
            if (!started) return

            val now = System.currentTimeMillis()
            playImpact(if (isHourlyMark(now)) hourlyTrack else normalTrack)

            // Align each hit to the next wall-clock second to avoid accumulated drift.
            val delay = 1000L - (System.currentTimeMillis() % 1000L)
            handler.postDelayed(this, delay.coerceAtLeast(20L))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean(MainActivity.KEY_CLOCK_READY, false) ||
            !prefs.getBoolean(MainActivity.KEY_SOUND, true)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = notification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startTickLoop()
        // Android must not restart audio separately from the visible activity.
        return START_NOT_STICKY
    }

    private fun startTickLoop() {
        if (started) return
        started = true
        try {
            normalTrack = buildTrack(makeImpact(hourly = false))
            hourlyTrack = buildTrack(makeImpact(hourly = true))
            handler.removeCallbacks(tickLoop)
            val delay = 1000L - (System.currentTimeMillis() % 1000L)
            handler.postDelayed(tickLoop, delay.coerceAtLeast(20L))
        } catch (_: Exception) {
            started = false
            releaseTracks()
            stopSelf()
        }
    }

    private fun buildTrack(samples: ShortArray): AudioTrack {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val player = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()

        val written = player.write(samples, 0, samples.size)
        if (written != samples.size || player.state != AudioTrack.STATE_INITIALIZED) {
            player.release()
            throw IllegalStateException("Could not prepare the clock sound")
        }

        // Constant app-side mix level; Android's regular media-volume control is respected.
        player.setVolume(FIXED_GAIN)
        return player
    }

    private fun makeImpact(hourly: Boolean): ShortArray {
        val duration = if (hourly) 0.72 else 0.52
        val samples = ShortArray((SAMPLE_RATE * duration).toInt())

        for (i in samples.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val noise = sin(i * 12.9898) * sin(i * 78.233)
            val attack = if (t < 0.012) noise * exp(-t * 430.0) * 0.19 else 0.0
            val lowBody = sin(2.0 * PI * 112.0 * t) * 0.43 * exp(-t * 8.4)
            val hollowBody = sin(2.0 * PI * 176.0 * t) * 0.31 * exp(-t * 9.3)
            val cavityTone = sin(2.0 * PI * 264.0 * t) * 0.14 * exp(-t * 12.0)
            val mutedRim = sin(2.0 * PI * 396.0 * t) * 0.045 * exp(-t * 20.0)

            // The hourly variant adds a few quiet, delayed low-frequency reflections.
            val echoScale = if (hourly) 1.0 else 0.48
            val echo1Time = t - 0.105
            val echo2Time = t - 0.235
            val echo3Time = t - 0.385
            val echo1 = if (echo1Time >= 0.0) {
                sin(2.0 * PI * 176.0 * echo1Time) *
                    (0.135 * echoScale) * exp(-echo1Time * 7.7)
            } else 0.0
            val echo2 = if (echo2Time >= 0.0) {
                sin(2.0 * PI * 148.0 * echo2Time) *
                    (0.082 * echoScale) * exp(-echo2Time * 7.0)
            } else 0.0
            val echo3 = if (hourly && echo3Time >= 0.0) {
                sin(2.0 * PI * 132.0 * echo3Time) * 0.045 * exp(-echo3Time * 6.5)
            } else 0.0

            val mixed = attack + lowBody + hollowBody + cavityTone +
                mutedRim + echo1 + echo2 + echo3
            samples[i] = (mixed * 26000.0).toInt()
                .coerceIn(-32768, 32767).toShort()
        }
        return samples
    }

    private fun isHourlyMark(now: Long): Boolean {
        val prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE)
        return when (prefs.getString(MainActivity.KEY_MODE, MainActivity.MODE_CLOCK)) {
            MainActivity.MODE_TIMER -> {
                val configured = prefs.getBoolean(MainActivity.KEY_TIMER_CONFIGURED, false)
                val running = prefs.getBoolean(MainActivity.KEY_TIMER_RUNNING, false)
                if (!configured || !running) {
                    lastTimerSecond = null
                    false
                } else {
                    val remaining = (prefs.getLong(MainActivity.KEY_TIMER_END, 0L) - now)
                        .coerceAtLeast(0L)
                    val initialRemaining = prefs.getLong(MainActivity.KEY_TIMER_REMAINING, 0L)
                    val runStartedAt = prefs.getLong(MainActivity.KEY_TIMER_END, 0L) -
                        initialRemaining
                    val elapsedSecond = ((now - runStartedAt) / 1000L).coerceAtLeast(0L)
                    val previousSecond = lastTimerSecond
                    lastTimerSecond = elapsedSecond
                    // Echo once at each full elapsed hour, but not after the timer completes.
                    remaining > 0L && previousSecond != null &&
                        elapsedSecond > previousSecond &&
                        previousSecond / 3600L < elapsedSecond / 3600L
                }
            }
            else -> {
                lastTimerSecond = null
                val base = prefs.getLong(MainActivity.KEY_CLOCK_BASE, 0L)
                val anchor = prefs.getLong(MainActivity.KEY_CLOCK_ANCHOR, now)
                val elapsed = ((now - anchor) / 1000L).coerceAtLeast(0L)
                val displayedSeconds = (base + elapsed) % 86400L
                displayedSeconds % 3600L == 0L
            }
        }
    }

    private fun playImpact(player: AudioTrack?) {
        if (player == null || player.state != AudioTrack.STATE_INITIALIZED) return
        try {
            if (player.playState == AudioTrack.PLAYSTATE_PLAYING) player.pause()
            player.setPlaybackHeadPosition(0)
            player.play()
        } catch (_: Exception) {
            // A missed sound must never interrupt the clock display.
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Clock ticking",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Persistent notification for the foreground clock sound."
            channel.setSound(null, null)
            channel.enableVibration(false)
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun notification(): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Doomsday Clock is running")
            .setContentText("A low mechanical impact sounds once each second.")
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(Notification.PRIORITY_LOW)
            .build()
    }

    private fun releaseTracks() {
        try { normalTrack?.pause(); normalTrack?.release() } catch (_: Exception) { }
        try { hourlyTrack?.pause(); hourlyTrack?.release() } catch (_: Exception) { }
        normalTrack = null
        hourlyTrack = null
    }

    override fun onDestroy() {
        started = false
        handler.removeCallbacksAndMessages(null)
        releaseTracks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "doomsday_clock_playback"
        private const val NOTIFICATION_ID = 701
        private const val SAMPLE_RATE = 22050
        private const val FIXED_GAIN = 0.58f
    }
}
