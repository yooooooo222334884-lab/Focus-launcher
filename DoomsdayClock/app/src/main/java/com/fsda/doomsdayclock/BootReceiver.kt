package com.fsda.doomsdayclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val p = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean(MainActivity.KEY_CLOCK_READY, false) ||
            !p.getBoolean(MainActivity.KEY_SOUND, true)) return
        // A process/device restart means the clock UI is no longer visible.
        p.edit().putBoolean(ClockHomeActivity.KEY_APP_VISIBLE, false).apply()
        val service = Intent(context, ClockService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service)
            else context.startService(service)
        } catch (_: Exception) {
            // Vendor background restrictions can defer automatic startup.
        }
    }
}
