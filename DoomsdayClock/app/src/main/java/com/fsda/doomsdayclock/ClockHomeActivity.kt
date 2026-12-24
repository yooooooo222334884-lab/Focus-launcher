package com.fsda.doomsdayclock

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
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
import android.widget.TextView
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Main clock screen. One shared clock/timer state is used in both modes.
 * Audio is intentionally stopped while this Activity is visible and moved
 * to ClockService only when the Activity is paused/backgrounded.
 */
class ClockHomeActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE) }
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
            val delay = 1000L - (System.currentTimeMillis() % 1000L)
            handler.postDelayed(this, delay.coerceAtLeast(20L))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.black)
        enterImmersive()
        buildUi()
        applySavedBackground()

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 43)
        }
        if (!prefs.getBoolean(MainActivity.KEY_CLOCK_READY, false)) {
            showClockSetup(initial = true)
        }
    }

    override fun onResume() {
        super.onResume()
        // Mark the UI visible before stopping the service. If a prior start is
        // still shutting down, its tick loop also checks this flag before audio.
        prefs.edit().putBoolean(KEY_APP_VISIBLE, true).apply()
        stopService(Intent(this, ClockService::class.java))
        enterImmersive()
        updateDisplay()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        // Start the foreground service while the Activity is still foreground-
        // eligible. It stays silent until onStop marks this Activity hidden.
        handler.removeCallbacks(ticker)
        midnightAnimator?.cancel()
        if (::timeText.isInitialized) timeText.alpha = 1f
        if (prefs.getBoolean(MainActivity.KEY_CLOCK_READY, false) &&
            prefs.getBoolean(MainActivity.KEY_SOUND, true)
        ) {
            startClockService()
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        prefs.edit().putBoolean(KEY_APP_VISIBLE, false).apply()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        midnightAnimator?.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun enterImmersive() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun buildUi() {
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))

        background = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.BLACK)
        }
        stage.addView(background, FrameLayout.LayoutParams(-1, -1))

        // Dark veil keeps the display readable over any chosen photograph.
        stage.addView(
            View(this).apply { setBackgroundColor(Color.argb(145, 0, 0, 0)) },
            FrameLayout.LayoutParams(-1, -1)
        )

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(10), dp(24), dp(14))
        }
        stage.addView(column, FrameLayout.LayoutParams(-1, -1))

        val title = TextView(this).apply {
            text = "DOOMSDAY  /  CLOCK"
            setTextColor(Color.rgb(207, 166, 111))
            textSize = 13f
            letterSpacing = .24f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        column.addView(title, LinearLayout.LayoutParams(-1, dp(30)))

        val subtitle = TextView(this).apply {
            text = "TIME IS ALWAYS MOVING"
            setTextColor(Color.rgb(145, 145, 145))
            textSize = 9f
            letterSpacing = .22f
            gravity = Gravity.CENTER
        }
        column.addView(subtitle, LinearLayout.LayoutParams(-1, dp(18)))

        timeText = TextView(this).apply {
            text = "00:00:00"
            setTextColor(Color.WHITE)
            textSize = 52f
            gravity = Gravity.CENTER
            typeface = Typeface.create("monospace", Typeface.NORMAL)
            includeFontPadding = false
            setShadowLayer(16f, 0f, 0f, Color.BLACK)
        }
        column.addView(timeText, LinearLayout.LayoutParams(-1, 0, 1f))

        statusText = TextView(this).apply {
            text = "INITIALISING"
            setTextColor(Color.rgb(205, 190, 172))
            textSize = 10f
            letterSpacing = .14f
            gravity = Gravity.CENTER
        }
        column.addView(statusText, LinearLayout.LayoutParams(-1, dp(27)))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        clockButton = makeButton("CLOCK") { selectMode(MainActivity.MODE_CLOCK) }
        timerButton = makeButton("TIMER") { selectMode(MainActivity.MODE_TIMER) }
        setButton = makeButton("SET") {
            if (mode() == MainActivity.MODE_CLOCK) showClockSetup(initial = false)
            else showTimerSetup()
        }
        pauseButton = makeButton("PAUSE") { togglePause() }
        imageButton = makeButton("BACKGROUND") { chooseBackground() }
        soundButton = makeButton("SOUND ON") { toggleSound() }

        val buttons = listOf(clockButton, timerButton, setButton, pauseButton, imageButton, soundButton)
        buttons.forEachIndexed { index, button ->
            val params = LinearLayout.LayoutParams(0, dp(42), 1f)
            if (index > 0) params.marginStart = dp(4)
            if (index < buttons.lastIndex) params.marginEnd = dp(4)
            controls.addView(button, params)
        }
        column.addView(controls, LinearLayout.LayoutParams(-1, dp(42)))

        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> resizeStage() }
        setContentView(root)
        root.post { resizeStage() }
    }

    private fun resizeStage() {
        val width = root.width
        val height = root.height
        if (width < 1 || height < 1) return
        val ratio = 16.0 / 9.0
        val wide = width.toDouble() / height.toDouble() > ratio
        val targetWidth = if (wide) (height * ratio).toInt() else width
        val targetHeight = if (wide) height else (width / ratio).toInt()
        val params = stage.layoutParams as FrameLayout.LayoutParams
        if (params.width != targetWidth || params.height != targetHeight) {
            params.width = targetWidth
            params.height = targetHeight
            params.gravity = Gravity.CENTER
            stage.layoutParams = params
        }
    }

    private fun makeButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 8.5f
        letterSpacing = .05f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = GradientDrawable().apply {
            setColor(Color.argb(205, 13, 13, 13))
            setStroke(dp(1), Color.rgb(119, 89, 57))
            cornerRadius = dp(6).toFloat()
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun mode(): String =
        prefs.getString(MainActivity.KEY_MODE, MainActivity.MODE_CLOCK) ?: MainActivity.MODE_CLOCK

    private fun blinkAtMidnight() {
        midnightAnimator?.cancel()
        timeText.alpha = 1f
        midnightAnimator = ObjectAnimator.ofFloat(timeText, View.ALPHA, 1f, .08f, 1f).apply {
            duration = 500L
            repeatCount = 5
            interpolator = LinearInterpolator()
            start()
        }
    }

    private fun selectMode(newMode: String) {
        prefs.edit().putString(MainActivity.KEY_MODE, newMode).apply()
        updateDisplay()
        if (newMode == MainActivity.MODE_TIMER &&
            !prefs.getBoolean(MainActivity.KEY_TIMER_CONFIGURED, false)
        ) {
            showTimerSetup()
        }
    }

    private fun updateDisplay() {
        if (!::timeText.isInitialized) return

        if (mode() == MainActivity.MODE_CLOCK) {
            val base = prefs.getLong(MainActivity.KEY_CLOCK_BASE, 0L)
            val anchor = prefs.getLong(MainActivity.KEY_CLOCK_ANCHOR, System.currentTimeMillis())
            val now = System.currentTimeMillis()
            // Count whole wall-clock seconds so the display changes on exact second boundaries.
            val elapsed = (now / 1000L - anchor / 1000L).coerceAtLeast(0L)
            val total = base + elapsed
            val value = total % 86400L
            val dayIndex = total / 86400L
            val previous = lastClockDayIndex
            if (previous != null && dayIndex > previous) blinkAtMidnight()
            lastClockDayIndex = dayIndex

            timeText.text = String.format(
                Locale.US, "%02d:%02d:%02d",
                value / 3600L, (value % 3600L) / 60L, value % 60L
            )
            statusText.text = "24-HOUR CLOCK  •  COUNTING UP"
            pauseButton.visibility = View.INVISIBLE
        } else {
            val configured = prefs.getBoolean(MainActivity.KEY_TIMER_CONFIGURED, false)
            if (!configured) {
                timeText.text = "00:00:00:00:00"
                statusText.text = "TIMER NOT SET  •  PRESS SET"
            } else {
                val running = prefs.getBoolean(MainActivity.KEY_TIMER_RUNNING, false)
                val rawRemaining = if (running) {
                    prefs.getLong(MainActivity.KEY_TIMER_END, 0L) - System.currentTimeMillis()
                } else {
                    prefs.getLong(MainActivity.KEY_TIMER_REMAINING, 0L)
                }
                val remaining = if (rawRemaining > 0L) {
                    ((rawRemaining + 999L) / 1000L) * 1000L
                } else 0L

                if (running && rawRemaining <= 0L) {
                    prefs.edit()
                        .putBoolean(MainActivity.KEY_TIMER_RUNNING, false)
                        .putLong(MainActivity.KEY_TIMER_REMAINING, 0L)
                        .apply()
                }
                timeText.text = formatTimer(remaining)
                statusText.text = when {
                    remaining == 0L -> "TIMER COMPLETE"
                    running -> "COUNTDOWN RUNNING"
                    else -> "TIMER PAUSED"
                }
            }
            val configured = prefs.getBoolean(MainActivity.KEY_TIMER_CONFIGURED, false)
            pauseButton.visibility = if (configured) View.VISIBLE else View.INVISIBLE
            pauseButton.text = if (prefs.getBoolean(MainActivity.KEY_TIMER_RUNNING, false)) "PAUSE" else "RESUME"
        }

        clockButton.alpha = if (mode() == MainActivity.MODE_CLOCK) 1f else .55f
        timerButton.alpha = if (mode() == MainActivity.MODE_TIMER) 1f else .55f
        soundButton.text = if (prefs.getBoolean(MainActivity.KEY_SOUND, true)) "SOUND ON" else "SOUND OFF"
        soundButton.alpha = if (prefs.getBoolean(MainActivity.KEY_SOUND, true)) 1f else .55f
    }

    // Calendar-aware five-part display: months, days, hours, minutes, seconds.
    private fun formatTimer(milliseconds: Long): String {
        val now = ZonedDateTime.now()
        val target = now.plusNanos(milliseconds.coerceAtLeast(0L) * 1_000_000L)
        var cursor = now

        val months = ChronoUnit.MONTHS.between(cursor, target).toInt().coerceAtLeast(0)
        cursor = cursor.plusMonths(months.toLong())
        val days = ChronoUnit.DAYS.between(cursor, target).toInt().coerceAtLeast(0)
        cursor = cursor.plusDays(days.toLong())
        val hours = ChronoUnit.HOURS.between(cursor, target).toInt().coerceAtLeast(0)
        cursor = cursor.plusHours(hours.toLong())
        val minutes = ChronoUnit.MINUTES.between(cursor, target).toInt().coerceAtLeast(0)
        cursor = cursor.plusMinutes(minutes.toLong())
        val seconds = ChronoUnit.SECONDS.between(cursor, target).toInt().coerceAtLeast(0)

        return String.format(Locale.US, "%02d:%02d:%02d:%02d:%02d",
            months, days, hours, minutes, seconds)
    }

    private fun showClockSetup(initial: Boolean) {
        val field = EditText(this).apply {
            hint = "HHMMSS"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(6))
            textSize = 20f
            gravity = Gravity.CENTER
            if (!initial) {
                val base = prefs.getLong(MainActivity.KEY_CLOCK_BASE, 0L)
                val anchor = prefs.getLong(MainActivity.KEY_CLOCK_ANCHOR, System.currentTimeMillis())
                val value = (base + ((System.currentTimeMillis() - anchor) / 1000L).coerceAtLeast(0L)) % 86400L
                setText(String.format(Locale.US, "%02d%02d%02d",
                    value / 3600L, (value % 3600L) / 60L, value % 60L))
            }
        }

        val box = dialogBox("Enter six digits in 24-hour format. Example: 235950", field)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (initial) "Set your clock" else "Adjust clock")
            .setView(box)
            .setPositiveButton("START", null)
            .apply { if (!initial) setNegativeButton("CANCEL", null) }
            .create()

        dialog.setCancelable(!initial)
        dialog.setCanceledOnTouchOutside(!initial)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = parseClock(field.text.toString())
                if (value == null) {
                    field.error = "Use HHMMSS: hours 00–23, minutes/seconds 00–59"
                } else {
                    prefs.edit()
                        .putLong(MainActivity.KEY_CLOCK_BASE, value)
                        .putLong(MainActivity.KEY_CLOCK_ANCHOR, System.currentTimeMillis())
                        .putBoolean(MainActivity.KEY_CLOCK_READY, true)
                        .apply()
                    lastClockDayIndex = null
                    midnightAnimator?.cancel()
                    timeText.alpha = 1f
                    dialog.dismiss()
                    updateDisplay()
                }
            }
        }
        dialog.show()
    }

    private fun parseClock(raw: String): Long? {
        if (raw.length != 6 || raw.any { !it.isDigit() }) return null
        val hours = raw.substring(0, 2).toInt()
        val minutes = raw.substring(2, 4).toInt()
        val seconds = raw.substring(4, 6).toInt()
        if (hours !in 0..23 || minutes !in 0..59 || seconds !in 0..59) return null
        return hours * 3600L + minutes * 60L + seconds
    }

    private fun showTimerSetup() {
        val labels = listOf("MONTHS", "DAYS", "HOURS", "MINUTES", "SECONDS")
        val limits = intArrayOf(11, 30, 24, 59, 59)
        val values = intArrayOf(
            prefs.getInt(KEY_TIMER_MONTHS, 0),
            prefs.getInt(KEY_TIMER_DAYS, 0),
            prefs.getInt(KEY_TIMER_HOURS, 0),
            prefs.getInt(KEY_TIMER_MINUTES, 0),
            prefs.getInt(KEY_TIMER_SECONDS, 0)
        )

        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.rgb(12, 12, 12))
                setStroke(dp(1), Color.rgb(119, 89, 57))
                cornerRadius = dp(12).toFloat()
            }
        }

        panel.addView(TextView(this).apply {
            text = "SET COUNTDOWN"
            textSize = 13f
            letterSpacing = .18f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(211, 173, 126))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(-1, dp(24)))

        panel.addView(TextView(this).apply {
            text = "MONTHS : DAYS : HOURS : MIN : SEC   •   MAX 11:30:24:59:59"
            textSize = 8f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        }, LinearLayout.LayoutParams(-1, dp(20)))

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
                    setColor(Color.rgb(32, 30, 28))
                    setStroke(dp(1), Color.rgb(88, 72, 57))
                    cornerRadius = dp(5).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        }

        fun updateNumber(index: Int) {
            numbers[index].text = String.format(Locale.US, "%02d", values[index])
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
            summary.text = String.format(Locale.US, "%02d : %02d : %02d : %02d : %02d",
                values[0], values[1], values[2], values[3], values[4])
        }

        labels.forEachIndexed { index, label ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(3), dp(2), dp(3))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(22, 22, 22))
                    setStroke(dp(1), Color.rgb(69, 58, 48))
                    cornerRadius = dp(7).toFloat()
                }
            }
            cell.addView(TextView(this).apply {
                text = label
                textSize = 7f
                letterSpacing = .02f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(177, 164, 150))
            }, LinearLayout.LayoutParams(-1, dp(16)))

            val number = TextView(this).apply {
                text = String.format(Locale.US, "%02d", values[index])
                textSize = 19f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("monospace", Typeface.NORMAL)
                includeFontPadding = false
            }
            numbers.add(number)
            cell.addView(number, LinearLayout.LayoutParams(-1, dp(30)))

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
            controls.addView(minus, LinearLayout.LayoutParams(dp(27), dp(25)).apply {
                marginEnd = dp(3)
            })
            controls.addView(plus, LinearLayout.LayoutParams(dp(27), dp(25)).apply {
                marginStart = dp(3)
            })
            cell.addView(controls, LinearLayout.LayoutParams(-1, dp(28)))

            row.addView(cell, LinearLayout.LayoutParams(0, dp(82), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        panel.addView(row, LinearLayout.LayoutParams(-1, dp(86)))

        refreshSummary()
        panel.addView(summary, LinearLayout.LayoutParams(-1, dp(22)))
        panel.addView(error, LinearLayout.LayoutParams(-1, dp(18)))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun actionButton(label: String, primary: Boolean, action: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 10f
                letterSpacing = .05f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                background = GradientDrawable().apply {
                    setColor(if (primary) Color.rgb(105, 76, 48) else Color.rgb(31, 29, 27))
                    setStroke(dp(1), if (primary) Color.rgb(184, 137, 89) else Color.rgb(83, 70, 59))
                    cornerRadius = dp(6).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        }

        val cancel = actionButton("CANCEL", false) { dialog.dismiss() }
        val start = actionButton("START TIMER", true) {
            if (values.all { it == 0 }) {
                error.text = "Set at least one second."
                return@actionButton
            }

            val now = ZonedDateTime.now()
            val target = now.plusMonths(values[0].toLong())
                .plusDays(values[1].toLong())
                .plusHours(values[2].toLong())
                .plusMinutes(values[3].toLong())
                .plusSeconds(values[4].toLong())

            val maximum = now.plusMonths(11).plusDays(30)
                .plusHours(24).plusMinutes(59).plusSeconds(59)
            if (target.isAfter(maximum)) {
                error.text = "Maximum is 11:30:24:59:59."
                return@actionButton
            }

            val duration = target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
            if (duration < 1000L) {
                error.text = "Set a duration of at least one second."
                return@actionButton
            }

            prefs.edit()
                .putBoolean(MainActivity.KEY_TIMER_CONFIGURED, true)
                .putBoolean(MainActivity.KEY_TIMER_RUNNING, true)
                .putLong(MainActivity.KEY_TIMER_END, System.currentTimeMillis() + duration)
                .putLong(MainActivity.KEY_TIMER_REMAINING, duration)
                .putString(MainActivity.KEY_MODE, MainActivity.MODE_TIMER)
                .putInt(KEY_TIMER_MONTHS, values[0])
                .putInt(KEY_TIMER_DAYS, values[1])
                .putInt(KEY_TIMER_HOURS, values[2])
                .putInt(KEY_TIMER_MINUTES, values[3])
                .putInt(KEY_TIMER_SECONDS, values[4])
                .apply()

            dialog.dismiss()
            updateDisplay()
        }

        actions.addView(cancel, LinearLayout.LayoutParams(0, dp(34), 1f).apply {
            marginEnd = dp(5)
        })
        actions.addView(start, LinearLayout.LayoutParams(0, dp(34), 1.25f).apply {
            marginStart = dp(5)
        })
        panel.addView(actions, LinearLayout.LayoutParams(-1, dp(38)))

        dialog.setContentView(panel)
        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * .94f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    private fun togglePause() {
        if (!prefs.getBoolean(MainActivity.KEY_TIMER_CONFIGURED, false)) {
            showTimerSetup()
            return
        }

        if (prefs.getBoolean(MainActivity.KEY_TIMER_RUNNING, false)) {
            val left = (prefs.getLong(MainActivity.KEY_TIMER_END, 0L) -
                System.currentTimeMillis()).coerceAtLeast(0L)
            prefs.edit()
                .putBoolean(MainActivity.KEY_TIMER_RUNNING, false)
                .putLong(MainActivity.KEY_TIMER_REMAINING, left)
                .apply()
        } else {
            val left = prefs.getLong(MainActivity.KEY_TIMER_REMAINING, 0L).coerceAtLeast(0L)
            if (left > 0L) {
                prefs.edit()
                    .putBoolean(MainActivity.KEY_TIMER_RUNNING, true)
                    .putLong(MainActivity.KEY_TIMER_END, System.currentTimeMillis() + left)
                    .apply()
            }
        }
        updateDisplay()
    }

    private fun toggleSound() {
        val enabled = !prefs.getBoolean(MainActivity.KEY_SOUND, true)
        prefs.edit().putBoolean(MainActivity.KEY_SOUND, enabled).apply()
        if (!enabled) stopService(Intent(this, ClockService::class.java))
        updateDisplay()
    }

    private fun startClockService() {
        val serviceIntent = Intent(this, ClockService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
            else startService(serviceIntent)
        } catch (_: Exception) {
            // Android/OEM background policies can block an automatic restart.
        }
    }

    private fun chooseBackground() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_IMAGE)
    }

    @Deprecated("Uses Android's document picker and persisted URI permissions.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            prefs.edit().putString(MainActivity.KEY_BG, uri.toString()).apply()
            applySavedBackground()
        }
    }

    private fun applySavedBackground() {
        if (!::background.isInitialized) return
        val value = prefs.getString(MainActivity.KEY_BG, null)
        if (value.isNullOrEmpty()) {
            background.setImageDrawable(null)
            background.setBackgroundColor(Color.BLACK)
            return
        }
        try {
            val uri = Uri.parse(value)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri).use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val display = resources.displayMetrics
            val maxSide = maxOf(display.widthPixels, display.heightPixels).coerceAtLeast(1)
            var sample = 1
            while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri).use { stream ->
                background.setImageBitmap(BitmapFactory.decodeStream(stream, null, options))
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

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val KEY_APP_VISIBLE = "clock_app_visible"
        private const val KEY_TIMER_MONTHS = "timer_months"
        private const val KEY_TIMER_DAYS = "timer_days"
        private const val KEY_TIMER_HOURS = "timer_hours"
        private const val KEY_TIMER_MINUTES = "timer_minutes"
        private const val KEY_TIMER_SECONDS = "timer_seconds"
        private const val REQUEST_IMAGE = 402
    }
}
