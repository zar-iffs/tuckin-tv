package my.tuckin.tv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.PinPolicy
import my.tuckin.tv.logic.Schedule
import java.time.Instant
import java.time.ZonedDateTime

/**
 * One screen for every PIN task: the night lock, a test of the lock, and setting or changing the PIN.
 * It works with the remote's D-pad (on-screen keypad) and with the remote's number keys.
 */
class PinActivity : Activity() {

    private enum class Stage {
        ENTER_LOCK, ENTER_SHORTS, ENTER_TOGGLE, ENTER_BEDTIME, ENTER_TEST, SET_OLD, SET_NEW, SET_CONFIRM, CHOICE, SHORTS_CHOICE, BEDTIME_CHOICE, TEST_OK
    }

    private lateinit var store: Store
    private val config = Config()
    private var mode = MODE_LOCK
    private var stage = Stage.ENTER_LOCK
    private val entry = StringBuilder()
    private var firstNew: String? = null
    private var message = ""
    private var toggleKey = ""
    private var toggleValue = false

    private lateinit var root: LinearLayout
    private var dotsView: TextView? = null
    private var messageView: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true) // not available on Android 8.0

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BACKGROUND)
        }
        setContentView(root)
        if (!applyIntent(intent)) {
            finish() // nothing to check against
            return
        }
        render()
    }

    /** The screen is single-instance: the night lock can arrive while the Shorts screen is up. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (applyIntent(intent)) render() else finish()
    }

    private fun applyIntent(i: Intent): Boolean {
        mode = i.getStringExtra(EXTRA_MODE) ?: MODE_LOCK
        if (mode != MODE_SET && !store.hasPin()) return false
        stage = when (mode) {
            MODE_TEST -> Stage.ENTER_TEST
            MODE_SHORTS -> Stage.ENTER_SHORTS
            MODE_TOGGLE -> Stage.ENTER_TOGGLE
            MODE_BEDTIME -> Stage.ENTER_BEDTIME
            MODE_SET -> if (store.hasPin()) Stage.SET_OLD else Stage.SET_NEW
            else -> Stage.ENTER_LOCK
        }
        entry.setLength(0)
        firstNew = null
        message = ""
        toggleKey = i.getStringExtra(EXTRA_KEY) ?: ""
        toggleValue = i.getBooleanExtra(EXTRA_VALUE, false)
        currentMode = mode
        return true
    }

    override fun onResume() {
        super.onResume()
        visible = true
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    @Deprecated("Back is ignored on the night lock; on Shorts it leaves the Short; other modes just close.")
    override fun onBackPressed() {
        when (mode) {
            MODE_LOCK -> Unit
            MODE_SHORTS -> {
                // Close the PIN screen, then back out of the paused Short so YouTube does not resume it.
                // If the service is not running, fall back to the home screen.
                finish()
                if (!TuckInService.leaveShort()) {
                    try {
                        startActivity(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_HOME)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Throwable) {
                    }
                }
            }
            else -> finish()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isEntryStage()) {
            val digit = digitOf(keyCode)
            if (digit != null) {
                addDigit(digit)
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_CLEAR) {
                backspace()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---- Screens -----------------------------------------------------------------------------

    private fun render() {
        root.removeAllViews()
        dotsView = null
        messageView = null
        when (stage) {
            Stage.CHOICE -> renderChoice()
            Stage.SHORTS_CHOICE -> renderShortsChoice()
            Stage.BEDTIME_CHOICE -> renderBedtimeChoice()
            Stage.TEST_OK -> renderTestOk()
            else -> renderKeypad()
        }
    }

    /** A screen heading in the same font as the app title and the reminder card. */
    private fun heading(value: String, sizeSp: Float): TextView = Ui.text(this, value, sizeSp).apply {
        typeface = resources.getFont(R.font.poppins_bold)
        gravity = Gravity.CENTER
    }

    private fun renderKeypad() {
        val (title, hint) = when (stage) {
            Stage.ENTER_LOCK -> "TV is locked for tonight" to "Parents: enter the PIN to continue"
            Stage.ENTER_TOGGLE ->
                "Parent PIN needed" to "Enter the PIN to turn off ${toggleLabel()}. Back = cancel."
            Stage.ENTER_BEDTIME ->
                "Parent PIN needed" to "Enter the PIN to change the bedtime. Back = cancel."
            Stage.ENTER_SHORTS ->
                "Shorts need a parent PIN" to "Parents: enter the PIN to allow Shorts. Back = leave."
            Stage.ENTER_TEST -> "Test of the night lock" to "Enter the PIN"
            Stage.SET_OLD -> "Change PIN" to "Enter the current PIN"
            Stage.SET_NEW -> "Choose a PIN" to "4 to 8 digits"
            Stage.SET_CONFIRM -> "Choose a PIN" to "Enter the same PIN again"
            else -> "" to ""
        }
        // Sized so the whole pad fits a 1080p TV (about 540 dp tall) with room to spare.
        root.addView(heading(title, 28f))
        root.addView(Ui.text(this, hint, 18f, 0xFFB0B8C0.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@PinActivity, 4), 0, Ui.dp(this@PinActivity, 8))
        })

        dotsView = Ui.text(this, dotsText(), 30f).apply { gravity = Gravity.CENTER }
        root.addView(dotsView)

        messageView = Ui.text(this, message, 18f, 0xFFFFB4A8.toInt()).apply {
            gravity = Gravity.CENTER
            minHeight = Ui.dp(this@PinActivity, 28)
            setPadding(0, Ui.dp(this@PinActivity, 4), 0, Ui.dp(this@PinActivity, 4))
        }
        root.addView(messageView)

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("Del", "0", "OK"),
        )
        var five: Button? = null
        for (row in rows) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (key in row) {
                val button = Ui.button(this, key, 100, 52, 22f) { onKey(key) }
                if (key == "5") five = button
                line.addView(button)
            }
            root.addView(line)
        }
        five?.post { five.requestFocus() }
    }

    private fun renderChoice() {
        root.addView(heading("PIN accepted", 34f))
        root.addView(Ui.text(this, "How should tonight go?", 20f, GOLD).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@PinActivity, 8), 0, Ui.dp(this@PinActivity, 24))
        })
        var first: Button? = null
        for (minutes in config.snoozeChoices) {
            val remind = Ui.button(
                this, "Remind me again in ${durationText(minutes)}", 520, 84, 26f,
            ) {
                store.setUnlockedUntil(Schedule.snoozeUntil(ZonedDateTime.now(), minutes))
                store.note("unlock", "snooze ${durationText(minutes)}")
                store.event("Night lock snoozed for ${durationText(minutes)}")
                finish()
            }
            if (first == null) first = remind
            root.addView(remind)
        }
        val off = Ui.button(
            this, "Off for today (until ${config.lockEnd})", 520, 84, 26f,
        ) {
            store.setOffUntil(Schedule.nextWindowEnd(ZonedDateTime.now(), config))
            store.note("unlock", "off until ${config.lockEnd}")
            store.event("Night lock off for today")
            finish()
        }
        root.addView(off)
        first?.post { first.requestFocus() }
    }

    private fun renderShortsChoice() {
        root.addView(heading("PIN accepted", 34f))
        root.addView(Ui.text(this, "Allow Shorts for how long? (Back = leave)", 20f, GOLD).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@PinActivity, 8), 0, Ui.dp(this@PinActivity, 24))
        })
        var first: Button? = null
        for (minutes in config.shortsAllowChoices) {
            val button = Ui.button(this, "Allow ${durationText(minutes)}", 520, 84, 26f) {
                store.setShortsUntil(Instant.now().plusSeconds(minutes * 60))
                store.note("shorts", "allowed ${durationText(minutes)} (PIN entered)")
                store.event("Shorts allowed for ${durationText(minutes)}")
                resumeMedia()
                finish()
            }
            if (first == null) first = button
            root.addView(button)
        }
        first?.post { first.requestFocus() }
    }

    private fun renderBedtimeChoice() {
        root.addView(heading("PIN accepted", 34f))
        root.addView(Ui.text(this, "The TV locks at bedtime; reminders 60 and 30 min before. Back = cancel.", 18f, 0xFFB0B8C0.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@PinActivity, 8), 0, Ui.dp(this@PinActivity, 16))
        })
        val current = store.bedtime()
        var focus: Button? = null
        for (time in Config.bedtimeChoices) {
            val label = if (time == current) "$time (current)" else time.toString()
            val button = Ui.button(this, label, 360, 44, 20f) {
                store.setBedtime(time)
                store.note("setting", "bedtime set to $time (PIN entered)")
                store.event("Bedtime set to $time")
                finish()
            }
            if (time == current) focus = button
            root.addView(button)
        }
        focus?.post { focus.requestFocus() }
    }

    private fun toggleLabel(): String = if (toggleKey == KEY_SHORTS) "the Shorts gate" else "the night lock"

    private fun durationText(minutes: Long): String = when {
        minutes % 60 == 0L && minutes == 60L -> "1 hour"
        minutes % 60 == 0L -> "${minutes / 60} hours"
        else -> "$minutes minutes"
    }

    private fun renderTestOk() {
        root.addView(heading("PIN is correct", 34f))
        root.addView(Ui.text(this, "The lock screen works. Nothing was changed.", 20f, 0xFFB0B8C0.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@PinActivity, 8), 0, Ui.dp(this@PinActivity, 24))
        })
        val close = Ui.button(this, "Close", 260, 84, 26f) { finish() }
        root.addView(close)
        close.post { close.requestFocus() }
    }

    // ---- Input -------------------------------------------------------------------------------

    private fun isEntryStage() =
        stage != Stage.CHOICE && stage != Stage.SHORTS_CHOICE && stage != Stage.BEDTIME_CHOICE && stage != Stage.TEST_OK

    private fun onKey(key: String) {
        when (key) {
            "Del" -> backspace()
            "OK" -> submit()
            else -> addDigit(key[0] - '0')
        }
    }

    private fun addDigit(d: Int) {
        if (entry.length >= PinPolicy.MAX_LENGTH) return
        entry.append(d)
        refreshEntry()
    }

    private fun backspace() {
        if (entry.isNotEmpty()) entry.setLength(entry.length - 1)
        refreshEntry()
    }

    private fun refreshEntry() {
        dotsView?.text = dotsText()
        messageView?.text = message
    }

    private fun dotsText(): String {
        val filled = "●".repeat(entry.length)
        val empty = "○".repeat((PinPolicy.MIN_LENGTH - entry.length).coerceAtLeast(0))
        return (filled + empty).toList().joinToString(" ")
    }

    private fun submit() {
        val pin = entry.toString()
        when (stage) {
            Stage.ENTER_LOCK, Stage.ENTER_SHORTS, Stage.ENTER_TOGGLE, Stage.ENTER_BEDTIME, Stage.ENTER_TEST, Stage.SET_OLD -> verify(pin)
            Stage.SET_NEW -> {
                if (!PinPolicy.isValid(pin)) {
                    fail("Use 4 to 8 digits")
                } else {
                    firstNew = pin
                    entry.setLength(0)
                    message = ""
                    stage = Stage.SET_CONFIRM
                    render()
                }
            }
            Stage.SET_CONFIRM -> {
                if (pin == firstNew) {
                    store.setPin(pin)
                    store.note("pin", "PIN saved")
                    store.event("PIN changed")
                    Toast.makeText(this, "PIN saved", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    firstNew = null
                    entry.setLength(0)
                    message = "The PINs did not match. Start again."
                    stage = Stage.SET_NEW
                    render()
                }
            }
            else -> Unit
        }
    }

    private fun verify(pin: String) {
        val wait = store.lockoutSecondsLeft()
        if (wait > 0) {
            fail("Too many wrong PINs. Try again in ${minutesText(wait)}.")
            return
        }
        if (pin.isNotEmpty() && store.checkPin(pin)) {
            store.recordRightPin()
            entry.setLength(0)
            message = ""
            if (stage == Stage.ENTER_LOCK && store.state().forceLockUntil.isAfter(Instant.now())) {
                // A test lock armed from the setup screen: a correct PIN simply ends the test.
                store.setForceLockUntil(Instant.EPOCH)
                store.note("unlock", "test lock cleared with PIN")
                finish()
                return
            }
            if (stage == Stage.ENTER_TOGGLE) {
                when (toggleKey) {
                    KEY_NIGHT -> store.setNightLockEnabled(toggleValue)
                    KEY_SHORTS -> store.setShortsGateEnabled(toggleValue)
                }
                store.note("setting", "${toggleLabel()} turned ${if (toggleValue) "on" else "off"} (PIN entered)")
                store.event("${toggleLabel().replaceFirstChar { it.uppercase() }.removePrefix("The ")} turned ${if (toggleValue) "on" else "off"}")
                finish()
                return
            }
            stage = when (stage) {
                Stage.ENTER_SHORTS -> Stage.SHORTS_CHOICE
                Stage.ENTER_BEDTIME -> Stage.BEDTIME_CHOICE
                Stage.ENTER_LOCK -> Stage.CHOICE
                Stage.ENTER_TEST -> Stage.TEST_OK
                else -> Stage.SET_NEW // SET_OLD
            }
            render()
        } else {
            store.recordWrongPin()
            val after = store.lockoutSecondsLeft()
            fail(if (after > 0) "Wrong PIN. Locked for ${minutesText(after)}." else "Wrong PIN")
        }
    }

    /** After a correct Shorts PIN, press "play" for the paused Short (best effort). */
    private fun resumeMedia() {
        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        } catch (_: Throwable) {
        }
    }

    private fun fail(text: String) {
        entry.setLength(0)
        message = text
        refreshEntry()
    }

    private fun minutesText(seconds: Long): String {
        val m = (seconds + 59) / 60
        return if (m <= 1) "1 minute" else "$m minutes"
    }

    private fun digitOf(keyCode: Int): Int? = when (keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
        else -> null
    }

    companion object {
        private const val GOLD = 0xFFF2C879.toInt()
        const val EXTRA_MODE = "mode"
        const val MODE_LOCK = "lock"
        const val MODE_TEST = "test"
        const val MODE_SET = "set"
        const val MODE_SHORTS = "shorts"
        const val MODE_TOGGLE = "toggle"
        const val MODE_BEDTIME = "bedtime"
        const val EXTRA_KEY = "key"
        const val EXTRA_VALUE = "value"
        const val KEY_NIGHT = "night"
        const val KEY_SHORTS = "shorts"

        /** True while the PIN screen is in front; the service uses it to avoid re-launching it. */
        @Volatile
        var visible = false

        /** Which mode the PIN screen is in (only meaningful while [visible]). */
        @Volatile
        var currentMode = ""
    }
}
