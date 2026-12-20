package com.fsda.doomsdayclock

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.ZonedDateTime
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var stage: FrameLayout
    private lateinit var background: ImageView
    private lateinit var timeText: TextView
    private lateinit var statusText: TextView
    private lateinit var clockButton: TextView
    private lateinit var timerButton: TextView
    private lateinit var setButton: TextView
    private lateinit var pauseButton: TextView
    private lateinit var imageButton: TextView
    private lateinit var soundButton: TextView

    private val ticker = object : Runnable {
        override fun run() {
            updateDisplay()
            handler.postDelayed(this, (1000L - System.currentTimeMillis() % 1000L).coerceAtLeast(30L))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.black)
        enterImmersive()
        buildUi()
        applySavedBackground()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 43)
        }
        if (!prefs.getBoolean(KEY_CLOCK_READY, false)) showClockSetup(true)
    }

    // Sound and UI updates are active only while this screen is in the foreground.
    override fun onResume() {
        super.onResume()
        enterImmersive()
        updateDisplay()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        if (prefs.getBoolean(KEY_CLOCK_READY, false) && prefs.getBoolean(KEY_SOUND, true)) {
            startClockService()
        }
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        stopService(Intent(this, ClockService::class.java))
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun enterImmersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun buildUi() {
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(stage)
        background = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.BLACK)
        }
        stage.addView(background, FrameLayout.LayoutParams(-1, -1))
        stage.addView(View(this).apply { setBackgroundColor(Color.argb(140, 0, 0, 0)) },
            FrameLayout.LayoutParams(-1, -1))

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(10), dp(24), dp(14))
        }
        stage.addView(column, FrameLayout.LayoutParams(-1, -1))

        val title = TextView(this).apply {
            text = "DOOMSDAY CLOCK"
            setTextColor(Color.rgb(194, 154, 99))
            textSize = 13f
            letterSpacing = .28f
            gravity = Gravity.CENTER
        }
        column.addView(title, LinearLayout.LayoutParams(-1, dp(28)))

        timeText = TextView(this).apply {
            text = "00:00:00"
            setTextColor(Color.WHITE)
            textSize = 52f
            gravity = Gravity.CENTER
            typeface = Typeface.create("monospace", Typeface.NORMAL)
            includeFontPadding = false
            setShadowLayer(12f, 0f, 0f, Color.BLACK)
        }
        column.addView(timeText, LinearLayout.LayoutParams(-1, 0, 1f))

        statusText = TextView(this).apply {
            text = "INITIALISING"
            setTextColor(Color.LTGRAY)
            textSize = 10f
            letterSpacing = .14f
            gravity = Gravity.CENTER
        }
        column.addView(statusText, LinearLayout.LayoutParams(-1, dp(26)))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        clockButton = makeButton("CLOCK") { selectMode(MODE_CLOCK) }
        timerButton = makeButton("TIMER") { selectMode(MODE_TIMER) }
        setButton = makeButton("SET") {
            if (mode() == MODE_CLOCK) showClockSetup(false) else showTimerSetup()
        }
        pauseButton = makeButton("PAUSE") { togglePause() }
        imageButton = makeButton("BACKGROUND") { chooseBackground() }
        soundButton = makeButton("SOUND ON") { toggleSound() }
        val buttons = listOf(clockButton, timerButton, setButton, pauseButton, imageButton, soundButton)
        buttons.forEachIndexed { index, button ->
            val p = LinearLayout.LayoutParams(0, dp(42), 1f)
            if (index > 0) p.marginStart = dp(4)
            if (index < buttons.lastIndex) p.marginEnd = dp(4)
            controls.addView(button, p)
        }
        column.addView(controls, LinearLayout.LayoutParams(-1, dp(42)))

        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> resizeStage() }
        setContentView(root)
        root.post { resizeStage() }
    }

    private fun resizeStage() {
        val w = root.width
        val h = root.height
        if (w < 1 || h < 1) return
        val ratio = 16.0 / 9.0
        val wide = w.toDouble() / h.toDouble() > ratio
        val targetW = if (wide) (h * ratio).toInt() else w
        val targetH = if (wide) h else (w / ratio).toInt()
        val lp = stage.layoutParams as FrameLayout.LayoutParams
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            lp.gravity = Gravity.CENTER
            stage.layoutParams = lp
        }
    }

    private fun makeButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 9f
        letterSpacing = .04f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = GradientDrawable().apply {
            setColor(Color.argb(185, 12, 12, 12))
            setStroke(dp(1), Color.rgb(92, 75, 57))
            cornerRadius = dp(4).toFloat()
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun mode() = prefs.getString(KEY_MODE, MODE_CLOCK) ?: MODE_CLOCK

    private fun selectMode(newMode: String) {
        prefs.edit().putString(KEY_MODE, newMode).apply()
        updateDisplay()
        if (newMode == MODE_TIMER && !prefs.getBoolean(KEY_TIMER_CONFIGURED, false)) showTimerSetup()
    }

    private fun updateDisplay() {
        if (!::timeText.isInitialized) return
        if (mode() == MODE_CLOCK) {
            val base = prefs.getLong(KEY_CLOCK_BASE, 0L)
            val anchor = prefs.getLong(KEY_CLOCK_ANCHOR, System.currentTimeMillis())
            val elapsed = ((System.currentTimeMillis() - anchor) / 1000L).coerceAtLeast(0L)
            val value = (base + elapsed) % 86400L
            timeText.text = String.format(Locale.US, "%02d:%02d:%02d",
                value / 3600L, (value % 3600L) / 60L, value % 60L)
            statusText.text = "24 HOUR CLOCK  •  COUNTING UP"
            pauseButton.visibility = View.INVISIBLE
        } else {
            val configured = prefs.getBoolean(KEY_TIMER_CONFIGURED, false)
            if (!configured) {
                timeText.text = "--:--:--"
                statusText.text = "TIMER NOT SET  •  PRESS SET"
            } else {
                val running = prefs.getBoolean(KEY_TIMER_RUNNING, false)
                val remaining = if (running)
                    (prefs.getLong(KEY_TIMER_END, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)
                else prefs.getLong(KEY_TIMER_REMAINING, 0L).coerceAtLeast(0L)
                if (running && remaining == 0L) {
                    prefs.edit().putBoolean(KEY_TIMER_RUNNING, false)
                        .putLong(KEY_TIMER_REMAINING, 0L).apply()
                }
                timeText.text = formatTimer(remaining)
                statusText.text = when {
                    remaining == 0L -> "TIMER COMPLETE"
                    running -> "COUNTDOWN RUNNING  •  MAXIMUM 11 MONTHS"
                    else -> "TIMER PAUSED"
                }
            }
            pauseButton.visibility = if (configured) View.VISIBLE else View.INVISIBLE
            pauseButton.text = if (prefs.getBoolean(KEY_TIMER_RUNNING, false)) "PAUSE" else "RESUME"
        }
        clockButton.alpha = if (mode() == MODE_CLOCK) 1f else .55f
        timerButton.alpha = if (mode() == MODE_TIMER) 1f else .55f
        soundButton.text = if (prefs.getBoolean(KEY_SOUND, true)) "SOUND ON" else "SOUND OFF"
        soundButton.alpha = if (prefs.getBoolean(KEY_SOUND, true)) 1f else .55f
    }

    private fun formatTimer(ms: Long): String {
        val total = ms / 1000L
        val days = total / 86400L
        val hours = (total % 86400L) / 3600L
        val minutes = (total % 3600L) / 60L
        val seconds = total % 60L
        return if (days > 0L) String.format(Locale.US, "%03d:%02d:%02d:%02d",
            days, hours, minutes, seconds)
        else String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    private fun showClockSetup(initial: Boolean) {
        val field = EditText(this).apply {
            hint = "HHMMSS"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(6))
            textSize = 20f
            gravity = Gravity.CENTER
            if (!initial) {
                val base = prefs.getLong(KEY_CLOCK_BASE, 0L)
                val anchor = prefs.getLong(KEY_CLOCK_ANCHOR, System.currentTimeMillis())
                val value = (base + ((System.currentTimeMillis() - anchor) / 1000L).coerceAtLeast(0L)) % 86400L
                setText(String.format(Locale.US, "%02d%02d%02d",
                    value / 3600L, (value % 3600L) / 60L, value % 60L))
            }
        }
        val box = dialogBox("Enter six digits in 24-hour format. Example: 235950", field)
        val dialog = AlertDialog.Builder(this).setTitle(if (initial) "Set your clock" else "Adjust clock")
            .setView(box).setPositiveButton("START", null)
            .apply { if (!initial) setNegativeButton("CANCEL", null) }.create()
        dialog.setCancelable(!initial)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val raw = field.text.toString()
                val value = parseClock(raw)
                if (value == null) field.error = "Enter valid HHMMSS (00–23, 00–59, 00–59)"
                else {
                    prefs.edit().putLong(KEY_CLOCK_BASE, value)
                        .putLong(KEY_CLOCK_ANCHOR, System.currentTimeMillis())
                        .putBoolean(KEY_CLOCK_READY, true).apply()
                    if (initial) prefs.edit().putBoolean(KEY_SOUND, true).apply()
                    dialog.dismiss()
                    updateDisplay()
                    if (prefs.getBoolean(KEY_SOUND, true)) startClockService()
                }
            }
        }
        dialog.show()
    }

    private fun parseClock(s: String): Long? {
        if (s.length != 6 || s.any { !it.isDigit() }) return null
        val h = s.substring(0, 2).toInt()
        val m = s.substring(2, 4).toInt()
        val sec = s.substring(4, 6).toInt()
        if (h !in 0..23 || m !in 0..59 || sec !in 0..59) return null
        return h * 3600L + m * 60L + sec
    }

    private fun showTimerSetup() {
        val labels = listOf("Months", "Days", "Hours", "Minutes", "Seconds")
        val max = listOf(11, 31, 23, 59, 59)
        val fields = ArrayList<EditText>()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        box.addView(TextView(this).apply {
            text = "Choose a duration of up to 11 calendar months."
            textSize = 13f
            setTextColor(Color.DKGRAY)
        }, LinearLayout.LayoutParams(-1, dp(34)))
        labels.forEachIndexed { index, label ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setTextColor(Color.DKGRAY)
            }, LinearLayout.LayoutParams(0, dp(42), 1f))
            val input = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setSingleLine(true)
                gravity = Gravity.CENTER
                textSize = 16f
                setText("0")
                filters = arrayOf(InputFilter.LengthFilter(2))
            }
            fields.add(input)
            line.addView(input, LinearLayout.LayoutParams(dp(92), dp(42)))
            box.addView(line, LinearLayout.LayoutParams(-1, dp(44)))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Set countdown")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("START", null).setNegativeButton("CANCEL", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val nums = ArrayList<Int>()
                for (i in fields.indices) {
                    val n = fields[i].text.toString().toIntOrNull() ?: 0
                    if (n > max[i]) {
                        fields[i].error = "Maximum " + max[i]
                        return@setOnClickListener
                    }
                    nums.add(n)
                }
                val now = ZonedDateTime.now()
                val target = now.plusMonths(nums[0].toLong()).plusDays(nums[1].toLong())
                    .plusHours(nums[2].toLong()).plusMinutes(nums[3].toLong()).plusSeconds(nums[4].toLong())
                if (target.isAfter(now.plusMonths(11))) {
                    fields[1].error = "This exceeds 11 months"
                    return@setOnClickListener
                }
                val duration = target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
                if (duration < 1000L) {
                    fields[4].error = "Enter at least 1 second"
                    return@setOnClickListener
                }
                prefs.edit().putBoolean(KEY_TIMER_CONFIGURED, true)
                    .putBoolean(KEY_TIMER_RUNNING, true)
                    .putLong(KEY_TIMER_END, System.currentTimeMillis() + duration)
                    .putLong(KEY_TIMER_REMAINING, duration)
                    .putString(KEY_MODE, MODE_TIMER).apply()
                dialog.dismiss()
                updateDisplay()
            }
        }
        dialog.show()
    }

    private fun togglePause() {
        if (!prefs.getBoolean(KEY_TIMER_CONFIGURED, false)) { showTimerSetup(); return }
        if (prefs.getBoolean(KEY_TIMER_RUNNING, false)) {
            val left = (prefs.getLong(KEY_TIMER_END, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)
            prefs.edit().putBoolean(KEY_TIMER_RUNNING, false).putLong(KEY_TIMER_REMAINING, left).apply()
        } else {
            val left = prefs.getLong(KEY_TIMER_REMAINING, 0L).coerceAtLeast(0L)
            if (left > 0L) prefs.edit().putBoolean(KEY_TIMER_RUNNING, true)
                .putLong(KEY_TIMER_END, System.currentTimeMillis() + left).apply()
        }
        updateDisplay()
    }

    private fun toggleSound() {
        val enabled = !prefs.getBoolean(KEY_SOUND, true)
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply()
        if (enabled) startClockService() else stopService(Intent(this, ClockService::class.java))
        updateDisplay()
    }

    private fun startClockService() {
        val i = Intent(this, ClockService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun chooseBackground() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(i, REQUEST_IMAGE)
    }

    @Deprecated("Uses the Android file picker and persisted URI permissions.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: Exception) { }
            prefs.edit().putString(KEY_BG, uri.toString()).apply()
            applySavedBackground()
        }
    }

    private fun applySavedBackground() {
        if (!::background.isInitialized) return
        val value = prefs.getString(KEY_BG, null)
        if (value.isNullOrEmpty()) {
            background.setImageDrawable(null)
            background.setBackgroundColor(Color.BLACK)
            return
        }
        try {
            contentResolver.openInputStream(Uri.parse(value)).use { stream ->
                background.setImageBitmap(BitmapFactory.decodeStream(stream))
            }
        } catch (_: Exception) {
            background.setImageDrawable(null)
            background.setBackgroundColor(Color.BLACK)
        }
    }

    private fun dialogBox(message: String, field: EditText): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(5), dp(20), dp(5))
        }
        box.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(Color.DKGRAY)
        }, LinearLayout.LayoutParams(-1, dp(44)))
        box.addView(field, LinearLayout.LayoutParams(-1, dp(54)))
        return box
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    companion object {
        const val PREFS = "doomsday_clock_settings"
        const val KEY_CLOCK_READY = "clock_ready"
        const val KEY_CLOCK_BASE = "clock_base_seconds"
        const val KEY_CLOCK_ANCHOR = "clock_anchor_millis"
        const val KEY_MODE = "mode"
        const val KEY_SOUND = "sound_enabled"
        const val KEY_BG = "background_uri"
        const val KEY_TIMER_CONFIGURED = "timer_configured"
        const val KEY_TIMER_RUNNING = "timer_running"
        const val KEY_TIMER_END = "timer_end_millis"
        const val KEY_TIMER_REMAINING = "timer_remaining_millis"
        const val MODE_CLOCK = "clock"
        const val MODE_TIMER = "timer"
        private const val REQUEST_IMAGE = 402
    }
}
