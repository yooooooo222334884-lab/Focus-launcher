package com.fsda.doomsdayclock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.IBinder

class ClockService : Service() {
    private val handler by lazy { Handler(mainLooper) }
    private var soundPool: SoundPool? = null
    private var tickSoundId = 0
    private var tickLoaded = false
    private var started = false

    private val tickLoop = object : Runnable {
        override fun run() {
            if (!started || !tickLoaded) return
            try {
                // Reuse the uploaded recording unchanged on every clock second.
                // Three streams let its full reverb tail play without cutting it off.
                soundPool?.play(tickSoundId, 1f, 1f, 1, 0, 1f)
            } catch (_: Exception) {
                // A missed sound must never interrupt the clock display.
            }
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
        return START_NOT_STICKY
    }

    private fun startTickLoop() {
        if (started) return
        started = true
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(attributes)
                .build()
            soundPool = pool
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (sampleId != tickSoundId || !started) return@setOnLoadCompleteListener
                if (status != 0) {
                    stopSelf()
                    return@setOnLoadCompleteListener
                }
                tickLoaded = true
                handler.removeCallbacks(tickLoop)
                val delay = 1000L - (System.currentTimeMillis() % 1000L)
                handler.postDelayed(tickLoop, delay.coerceAtLeast(20L))
            }
            tickSoundId = pool.load(this, R.raw.clock_tick, 1)
            if (tickSoundId == 0) stopSelf()
        } catch (_: Exception) {
            started = false
            releaseSound()
            stopSelf()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Clock ticking",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Foreground notification for the clock sound."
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
            .setContentText("Your clock sound plays once each second.")
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(Notification.PRIORITY_LOW)
            .build()
    }

    private fun releaseSound() {
        try {
            soundPool?.release()
        } catch (_: Exception) {
        }
        soundPool = null
        tickSoundId = 0
        tickLoaded = false
    }

    override fun onDestroy() {
        started = false
        handler.removeCallbacksAndMessages(null)
        releaseSound()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "doomsday_clock_playback"
        private const val NOTIFICATION_ID = 701
    }
}
