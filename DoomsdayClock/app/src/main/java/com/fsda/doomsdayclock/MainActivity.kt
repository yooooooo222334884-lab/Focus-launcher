package com.fsda.doomsdayclock

import android.Manifest
import android.app.Activity
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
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
import android.view.animation.LinearInterpolator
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
    private var lastClockDayIndex: Long? = null
    private var midnightAnimator: ObjectAnimator? = null

    private val ticker = object : Runnable {
        override fun run() {
            updateDisplay()
            scheduleNextTick()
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
        midnightAnimator?.cancel()
        if (::timeText.isInitialized) timeText.alpha = 1f
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        midnightAnimator?.cancel()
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

    private fun scheduleNextTick() {
        val now = System.currentTimeMillis()
        val delay = if (mode() == MODE_TIMER &&
            prefs.getBoolean(KEY_TIMER_CONFIGURED, false) &&
            prefs.getBoolean(KEY_TIMER_RUNNING, false)) {
            val end = prefs.getLong(KEY_TIMER_END, 0L)
            val remaining = end - now
            if (remaining > 0L) {
                val shownSeconds = (remaining + 999L) / 1000L
                val nextBoundary = end - (shownSeconds - 1L) * 1000L
                (nextBoundary - now).coerceAtLeast(20L)
            } else {
                30L
            }
        } else {
            1000L - (now % 1000L)
        }
        handler.postDelayed(ticker, delay.coerceIn(20L, 1000L))
    }

    private fun blinkAtMidnight() {
        midnightAnimator?.cancel()
        timeText.alpha = 1f
        midnightAnimator = ObjectAnimator.ofFloat(timeText, View.ALPHA, 1f, 0.08f, 1f).apply {
            duration = 500L
            repeatCount = 5
            interpolator = LinearInterpolator()
            start()
        }
    }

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
            val now = System.currentTimeMillis()
            // Compare whole wall-clock seconds so display changes exactly on each second boundary.
            val elapsed = (now / 1000L - anchor / 1000L).coerceAtLeast(0L)
            val totalClockSeconds = base + elapsed
            val value = totalClockSeconds % 86400L
            val clockDayIndex = totalClockSeconds / 86400L
            val previousDayIndex = lastClockDayIndex
            if (previousDayIndex != null && clockDayIndex > previousDayIndex) {
                blinkAtMidnight()
            }
            lastClockDayIndex = clockDayIndex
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
                val remainingMs = if (running)
                    prefs.getLong(KEY_TIMER_END, 0L) - System.currentTimeMillis()
                else prefs.getLong(KEY_TIMER_REMAINING, 0L)
                val remaining = if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) * 1000L else 0L
                if (running && remainingMs <= 0L) {
                    prefs.edit().putBoolean(KEY_TIMER_RUNNING, false)
                        .putLong(KEY_TIMER_REMAINING, 0L).apply()
                }
                timeText.text = formatTimer(remaining)
                statusText.text = when {
                    remaining == 0L -> "TIMER COMPLETE"
                    running -> "COUNTDOWN RUNNING"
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
                    lastClockDayIndex = null
                    midnightAnimator?.cancel()
                    timeText.alpha = 1f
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
        val labels = listOf("DAYS", "HOURS", "MINUTES", "SECONDS")
        val limits = intArrayOf(340, 23, 59, 59)
        val nowMs = System.currentTimeMillis()
        val savedMs = if (prefs.getBoolean(KEY_TIMER_CONFIGURED, false)) {
            if (prefs.getBoolean(KEY_TIMER_RUNNING, false))
                prefs.getLong(KEY_TIMER_END, nowMs) - nowMs
            else prefs.getLong(KEY_TIMER_REMAINING, 0L)
        } else 0L
        val totalSeconds = ((savedMs.coerceAtLeast(0L) + 999L) / 1000L)
        val values = intArrayOf(
            (totalSeconds / 86400L).coerceAtMost(340L).toInt(),
            ((totalSeconds % 86400L) / 3600L).toInt(),
            ((totalSeconds % 3600L) / 60L).toInt(),
            (totalSeconds % 60L).toInt()
        )

        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.rgb(13, 13, 13))
                setStroke(dp(1), Color.rgb(112, 86, 61))
                cornerRadius = dp(10).toFloat()
            }
        }

        val title = TextView(this).apply {
            text = "SET COUNTDOWN"
            textSize = 12f
            letterSpacing = .18f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(211, 173, 126))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        panel.addView(title, LinearLayout.LayoutParams(-1, dp(20)))

        val subtitle = TextView(this).apply {
            text = "Choose a duration · maximum 11 months"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        }
        panel.addView(subtitle, LinearLayout.LayoutParams(-1, dp(16)))

        val numbers = ArrayList<TextView>()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun stepButton(label: String, action: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.rgb(35, 32, 29))
                    setStroke(dp(1), Color.rgb(88, 72, 57))
                    cornerRadius = dp(5).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        }

        fun updateNumber(index: Int) {
            numbers[index].text = if (index == 0)
                String.format(Locale.US, "%02d", values[index])
            else String.format(Locale.US, "%02d", values[index])
        }

        val summary = TextView(this).apply {
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(207, 207, 207))
        }
        val error = TextView(this).apply {
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(230, 139, 109))
        }

        fun refreshSummary() {
            summary.text = String.format(
                Locale.US, "%dd   %02dh   %02dm   %02ds",
                values[0], values[1], values[2], values[3]
            )
        }

        labels.forEachIndexed { index, label ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(2), dp(2), dp(2))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(23, 23, 23))
                    setStroke(dp(1), Color.rgb(70, 59, 49))
                    cornerRadius = dp(6).toFloat()
                }
            }
            val caption = TextView(this).apply {
                text = label
                textSize = 8f
                letterSpacing = .05f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(177, 164, 150))
            }
            cell.addView(caption, LinearLayout.LayoutParams(-1, dp(14)))

            val number = TextView(this).apply {
                text = String.format(Locale.US, "%02d", values[index])
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("monospace", Typeface.NORMAL)
                includeFontPadding = false
            }
            numbers.add(number)
            cell.addView(number, LinearLayout.LayoutParams(-1, dp(28)))

            val controls = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val minus = stepButton("−") {
                values[index] = (values[index] - 1).coerceAtLeast(0)
                updateNumber(index)
                refreshSummary()
                error.text = ""
            }
            val plus = stepButton("+") {
                values[index] = (values[index] + 1).coerceAtMost(limits[index])
                updateNumber(index)
                refreshSummary()
                error.text = ""
            }
            controls.addView(minus, LinearLayout.LayoutParams(dp(25), dp(24)).apply {
                marginEnd = dp(4)
            })
            controls.addView(plus, LinearLayout.LayoutParams(dp(25), dp(24)).apply {
                marginStart = dp(4)
            })
            cell.addView(controls, LinearLayout.LayoutParams(-1, dp(25)))

            row.addView(cell, LinearLayout.LayoutParams(0, dp(72), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        panel.addView(row, LinearLayout.LayoutParams(-1, dp(76)))

        refreshSummary()
        panel.addView(summary, LinearLayout.LayoutParams(-1, dp(19)))
        panel.addView(error, LinearLayout.LayoutParams(-1, dp(15)))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun actionButton(label: String, primary: Boolean, action: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 10f
                letterSpacing = .04f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                background = GradientDrawable().apply {
                    setColor(if (primary) Color.rgb(105, 76, 48) else Color.rgb(31, 29, 27))
                    setStroke(dp(1), if (primary) Color.rgb(184, 137, 89) else Color.rgb(83, 70, 59))
                    cornerRadius = dp(5).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        }

        val cancel = actionButton("CANCEL", false) { dialog.dismiss() }
        val start = actionButton("START TIMER", true) {
            val now = ZonedDateTime.now()
            val target = now.plusDays(values[0].toLong())
                .plusHours(values[1].toLong())
                .plusMinutes(values[2].toLong())
                .plusSeconds(values[3].toLong())
            if (target.isAfter(now.plusMonths(11))) {
                error.text = "That duration is over the 11-month limit."
                return@actionButton
            }
            val duration = target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
            if (duration < 1000L) {
                error.text = "Set a duration of at least one second."
                return@actionButton
            }
            prefs.edit().putBoolean(KEY_TIMER_CONFIGURED, true)
                .putBoolean(KEY_TIMER_RUNNING, true)
                .putLong(KEY_TIMER_END, System.currentTimeMillis() + duration)
                .putLong(KEY_TIMER_REMAINING, duration)
                .putString(KEY_MODE, MODE_TIMER).apply()
            dialog.dismiss()
            updateDisplay()
        }
        actions.addView(cancel, LinearLayout.LayoutParams(0, dp(32), 1f).apply {
            marginEnd = dp(5)
        })
        actions.addView(start, LinearLayout.LayoutParams(0, dp(32), 1.25f).apply {
            marginStart = dp(5)
        })
        panel.addView(actions, LinearLayout.LayoutParams(-1, dp(34)))

        dialog.setContentView(panel)
        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.93f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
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
