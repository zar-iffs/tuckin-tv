package my.tuckin.tv

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.EventLog
import my.tuckin.tv.logic.Health
import my.tuckin.tv.logic.PauseKind
import my.tuckin.tv.logic.Schedule
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The app's front door: what is switched on, whether anything needs attention, the last few things
 * that happened, and the buttons to set the PIN, change the bedtime and open the two permission screens.
 * Selecting the title five times shows the technical details (for bug reports).
 */
class SetupActivity : Activity() {

    private lateinit var store: Store
    private val config: Config get() = store.config()
    private lateinit var summaryDot: View
    private lateinit var summaryText: TextView
    private lateinit var panel: LinearLayout
    private lateinit var versionLine: TextView
    private lateinit var nightRow: TvSwitchRow
    private lateinit var shortsRow: TvSwitchRow
    private lateinit var bedtimeButton: Button
    private var showDetails = false
    private var titleTaps = 0
    private var firstTapAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)

        // Two columns so everything fits on a 1080p TV without scrolling:
        // the status on the left, the switches and buttons on the right.
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@SetupActivity, 48), Ui.dp(this@SetupActivity, 12), Ui.dp(this@SetupActivity, 48), Ui.dp(this@SetupActivity, 12))
            setBackgroundColor(Ui.BACKGROUND)
        }
        // Left column: the title, the status headline, the rows and the version line (pinned to its bottom).
        // Right column: the switches and buttons. The title sits level with the first switch card, and the
        // version line ends level with the bottom of the last button, as the columns are equally tall.
        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@SetupActivity, 8), Ui.dp(this@SetupActivity, 14), Ui.dp(this@SetupActivity, 24), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        versionLine = Ui.text(this, "", 13f, DIM).apply {
            // The button's 6dp margin less the text's own descent, so the letters end level with the button.
            setPadding(Ui.dp(this@SetupActivity, 8), Ui.dp(this@SetupActivity, 4), 0, Ui.dp(this@SetupActivity, 3))
        }
        // Same height and margin as a switch card, so the title is centred on the first one.
        val header = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@SetupActivity, CARD_DP)).apply {
                topMargin = Ui.dp(this@SetupActivity, HEADER_DP + CARD_MARGIN_DP)
            }
        }
        header.addView(
            buildHeader(),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL or Gravity.START,
            ),
        )
        left.addView(header)
        left.addView(buildSummaryLine())
        left.addView(panel)
        left.addView(versionLine)
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@SetupActivity, 352),
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setPadding(0, Ui.dp(this@SetupActivity, HEADER_DP), 0, 0)
        }
        body.addView(left)
        body.addView(buttons)
        content.addView(body)

        shortsRow = TvSwitchRow(
            this, "Shorts gate", "Parent PIN to watch YouTube Shorts", 340,
        ) { requestChange(PinActivity.KEY_SHORTS, !store.shortsGateEnabled()) }
        nightRow = TvSwitchRow(
            this, "Night lock", "Reminders, then lock until ${config.lockEnd}", 340,
        ) { requestChange(PinActivity.KEY_NIGHT, !store.nightLockEnabled()) }
        buttons.addView(shortsRow)
        buttons.addView(nightRow)

        bedtimeButton = Ui.button(this, "", 340, 44, 20f) { changeBedtime() }
        buttons.addView(bedtimeButton)

        val setPin = Ui.button(this, "Set or change PIN", 340, 44, 20f) {
            startActivity(Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SET))
        }
        val test = Ui.button(this, "Test the lock screen", 340, 44, 20f) {
            startActivity(Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_TEST))
        }
        val access = Ui.button(this, "Open Accessibility settings", 340, 44, 20f) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        val notif = Ui.button(this, "Open notification access", 340, 44, 20f) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Throwable) {
                Toast.makeText(this, "Not available on this TV. Use the adb command in the README.", Toast.LENGTH_LONG).show()
            }
        }
        buttons.addView(setPin)
        buttons.addView(test)
        buttons.addView(access)
        buttons.addView(notif)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BACKGROUND)
            isFillViewport = true
            addView(content)
        })
        setPin.post { setPin.requestFocus() }
    }

    /** The sleepy TV from the launcher icon, then "Tuck-In" in white and "TV" in the icon's gold, in the banner's font. */
    private fun buildHeader(): View {
        val poppins = resources.getFont(R.font.poppins_bold)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isClickable = true
            setPadding(Ui.dp(this@SetupActivity, 8), 0, Ui.dp(this@SetupActivity, 10), 0)
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setColor(0xFF1B2128.toInt())
                        cornerRadius = Ui.dp(this@SetupActivity, 12).toFloat()
                    },
                )
                addState(intArrayOf(), GradientDrawable().apply { setColor(0) })
            }
            setOnClickListener { onTitleSelected() }
        }
        row.addView(ImageView(this).apply { setImageResource(R.drawable.icon_mark) })
        val name = Ui.text(this, "Tuck-In", 30f).apply {
            typeface = poppins
            letterSpacing = -0.01f
            setPadding(Ui.dp(this@SetupActivity, 12), 0, 0, 0)
        }
        val tv = Ui.text(this, "TV", 30f).apply {
            typeface = poppins
            letterSpacing = 0.03f
            setPadding(Ui.dp(this@SetupActivity, 8), 0, 0, 0)
            val w = paint.measureText("TV")
            paint.shader = LinearGradient(0f, 0f, w, textSize, 0xFFFFF3CF.toInt(), 0xFFF2B65F.toInt(), Shader.TileMode.CLAMP)
        }
        // The capitals sit a little high in the font's line box: nudge them down to centre on the TV's face.
        name.translationY = Ui.dp(this, 3).toFloat()
        tv.translationY = name.translationY
        row.addView(name)
        row.addView(tv)
        return row
    }

    private fun buildSummaryLine(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@SetupActivity, 8), Ui.dp(this@SetupActivity, 4), 0, 0)
        }
        summaryDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@SetupActivity, 9), Ui.dp(this@SetupActivity, 9)).apply {
                rightMargin = Ui.dp(this@SetupActivity, 8)
            }
        }
        summaryText = Ui.text(this, "", 16f)
        row.addView(summaryDot)
        row.addView(summaryText)
        return row
    }

    /** Five selections of the title within five seconds show or hide the technical details. */
    private fun onTitleSelected() {
        val now = SystemClock.elapsedRealtime()
        if (now - firstTapAt > 5000) {
            titleTaps = 0
            firstTapAt = now
        }
        titleTaps++
        if (titleTaps >= 5) {
            titleTaps = 0
            showDetails = !showDetails
            Toast.makeText(this, if (showDetails) "Details shown" else "Details hidden", Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        nightRow.checked = store.nightLockEnabled()
        shortsRow.checked = store.shortsGateEnabled()
        bedtimeButton.text = "Bedtime: ${store.bedtime()}"
        renderStatus()
    }

    /** Turning a switch on is free; turning one off needs the parent PIN (once a PIN is set). */
    private fun requestChange(key: String, newValue: Boolean) {
        if (!newValue && store.hasPin()) {
            startActivity(
                Intent(this, PinActivity::class.java)
                    .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_TOGGLE)
                    .putExtra(PinActivity.EXTRA_KEY, key)
                    .putExtra(PinActivity.EXTRA_VALUE, newValue),
            )
            return
        }
        when (key) {
            PinActivity.KEY_NIGHT -> store.setNightLockEnabled(newValue)
            PinActivity.KEY_SHORTS -> store.setShortsGateEnabled(newValue)
        }
        store.note("setting", "$key switch turned ${if (newValue) "on" else "off"}")
        val label = if (key == PinActivity.KEY_SHORTS) "Shorts gate" else "Night lock"
        store.event("$label turned ${if (newValue) "on" else "off"}")
        refresh()
    }

    /** Changing the bedtime needs the parent PIN once a PIN is set; before that it just steps to the next choice. */
    private fun changeBedtime() {
        if (store.hasPin()) {
            startActivity(
                Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_BEDTIME),
            )
            return
        }
        val choices = Config.bedtimeChoices
        val next = choices[(choices.indexOf(store.bedtime()) + 1) % choices.size]
        store.setBedtime(next)
        store.note("setting", "bedtime set to $next")
        store.event("Bedtime set to $next")
        refresh()
    }

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = ComponentName(this, TuckInService::class.java)
        return enabled.split(':').any {
            ComponentName.unflattenFromString(it) == me
        }
    }

    private fun watcherEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        val me = ComponentName(this, MediaWatcher::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** One clear phrase: off, paused (and until when), locked now, or when it locks next. */
    private fun nightLockText(now: ZonedDateTime): String {
        if (!store.nightLockEnabled()) return "OFF"
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val pause = Schedule.pause(now.toInstant(), store.state())
        return when {
            pause != null -> {
                val until = pause.until.atZone(ZoneId.systemDefault()).format(hhmm)
                val why = if (pause.kind == PauseKind.OFF_FOR_TODAY) "off for today" else "reminder snooze"
                "Paused until $until ($why)"
            }
            Schedule.inNightWindow(now.toLocalTime(), config) -> "Locked now, opens at ${config.lockEnd}"
            else -> "ON. Locks at ${config.lockStart}, opens at ${config.lockEnd}"
        }
    }

    private fun renderStatus() {
        val now = ZonedDateTime.now()
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val problems = Health.problems(
            pinSet = store.hasPin(),
            serviceOn = serviceEnabled(),
            shortsGateOn = store.shortsGateEnabled(),
            notificationAccess = watcherEnabled(),
        )
        val summary = Health.summary(problems, store.nightLockEnabled(), store.shortsGateEnabled())
        val (dot, color) = when (summary.level) {
            Health.Level.OK -> 0xFF5DCAA5.toInt() to 0xFF9FE1CB.toInt()
            Health.Level.PAUSED -> 0xFF878787.toInt() to GREY
            Health.Level.ATTENTION -> AMBER to AMBER
        }
        summaryDot.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(dot) }
        summaryText.text = summary.text
        summaryText.setTextColor(color)

        panel.removeAllViews()
        fun problem(label: String) = problems.firstOrNull { it.label == label }
        fun row(label: String, value: String, isProblem: Boolean = false) = addRow(label, value, if (isProblem) AMBER else GREY)

        problem("PIN")?.let { row("PIN", it.text, true) } ?: row("PIN", "set")
        problem("Service")?.let { row("Service", it.text, true) }
        val shorts = problem("Shorts gate")
        when {
            shorts != null -> row("Shorts gate", shorts.text, true)
            !store.shortsGateEnabled() -> row("Shorts gate", "OFF")
            store.shortsAllowed() ->
                row("Shorts gate", "Allowed until " + store.shortsAllowedUntil().atZone(ZoneId.systemDefault()).format(hhmm))
            else -> row("Shorts gate", "ON")
        }
        row("Night lock", nightLockText(now))
        if (store.nightLockEnabled()) row("Reminders", config.reminders.joinToString(" and "))

        panel.addView(spacer(18))
        panel.addView(Ui.text(this, "Recent", 16f))
        val events = store.recentEvents(3)
        if (events.isEmpty()) {
            panel.addView(spacer(4))
            panel.addView(Ui.text(this, "Nothing yet", 16f, GREY))
        }
        for (e in events) {
            addRow(EventLog.whenLabel(e, now), e.text, if (EventLog.isProblem(e)) AMBER else GREY, labelColor = GREY)
        }

        versionLine.text = "Version ${versionName()}"
        if (showDetails) {
            panel.addView(spacer(12))
            panel.addView(Ui.text(this, "Details", 16f))
            panel.addView(Ui.text(this, detailsText(now), 13f, GREY))
        }
    }

    private fun addRow(label: String, value: String, valueColor: Int, labelColor: Int = Color.WHITE) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@SetupActivity, 2), 0, Ui.dp(this@SetupActivity, 2))
        }
        row.addView(Ui.text(this, label, 16f, labelColor).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@SetupActivity, 128), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(Ui.text(this, value, 16f, valueColor).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        panel.addView(row)
    }

    private fun spacer(dp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, Ui.dp(this@SetupActivity, dp))
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (_: Throwable) {
        "?"
    }

    /** The technical lines that used to fill the screen. Only shown after selecting the title five times. */
    private fun detailsText(now: ZonedDateTime): String = buildString {
        appendLine("TV clock: ${now.format(DateTimeFormatter.ofPattern("HH:mm"))} ${ZoneId.systemDefault().id}")
        appendLine("Lock: ${config.lockStart} to ${config.lockEnd}   Reminders: ${config.reminders.joinToString(", ")}")
        appendLine("Last window seen: ${store.readNote("event")}")
        appendLine("Last lock attempt: ${store.readNote("lock")}")
        appendLine("Last reminder: ${store.readNote("banner")}")
        appendLine("Last Shorts gate: ${store.readNote("shorts")}")
        appendLine("Last YouTube reading: ${store.readNote("media")}")
        appendLine("Last night-lock choice: ${store.readNote("unlock")}")
        appendLine("Last switch change: ${store.readNote("setting")}")
        append("Last error: ${store.readNote("error")}")
    }

    private companion object {
        /** Space above the right column, and the size and margin of a [TvSwitchRow]. */
        const val HEADER_DP = 56
        const val CARD_DP = 56
        const val CARD_MARGIN_DP = 4
        const val AMBER = 0xFFF0B64A.toInt()
        const val GREY = 0xFFB0B8C0.toInt()
        const val DIM = 0xFF6B7178.toInt()
    }
}
