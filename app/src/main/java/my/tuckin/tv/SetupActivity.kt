package my.tuckin.tv

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.PauseKind
import my.tuckin.tv.logic.Schedule
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The app's front door: set or change the PIN, test the lock, open Accessibility settings,
 * and read the status lines (useful when something does not behave as expected).
 */
class SetupActivity : Activity() {

    private lateinit var store: Store
    private val config: Config get() = store.config()
    private lateinit var status: TextView
    private lateinit var content: LinearLayout
    private lateinit var nightRow: TvSwitchRow
    private lateinit var shortsRow: TvSwitchRow
    private lateinit var bedtimeButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)

        // Two columns so everything fits on a 1080p TV without scrolling:
        // status lines on the left, the four buttons on the right.
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@SetupActivity, 48), Ui.dp(this@SetupActivity, 12), Ui.dp(this@SetupActivity, 48), Ui.dp(this@SetupActivity, 12))
            setBackgroundColor(Ui.BACKGROUND)
        }
        content.addView(Ui.text(this, "Tuck-In TV", 28f))

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        status = Ui.text(this, "", 16f, 0xFFB0B8C0.toInt()).apply {
            setPadding(0, Ui.dp(this@SetupActivity, 12), Ui.dp(this@SetupActivity, 24), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@SetupActivity, 352),
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(this@SetupActivity, 8) }
        }
        body.addView(status)
        body.addView(buttons)
        content.addView(body)

        nightRow = TvSwitchRow(
            this, "Night lock", "Reminders, then lock until ${config.lockEnd}", 340,
        ) { requestChange(PinActivity.KEY_NIGHT, !store.nightLockEnabled()) }
        shortsRow = TvSwitchRow(
            this, "Shorts gate", "Parent PIN to watch YouTube Shorts", 340,
        ) { requestChange(PinActivity.KEY_SHORTS, !store.shortsGateEnabled()) }
        buttons.addView(nightRow)
        buttons.addView(shortsRow)

        bedtimeButton = Ui.button(this, "", 340, 40, 20f) { changeBedtime() }
        buttons.addView(bedtimeButton)

        val setPin = Ui.button(this, "Set or change PIN", 340, 40, 20f) {
            startActivity(Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SET))
        }
        val test = Ui.button(this, "Test the lock screen", 340, 40, 20f) {
            startActivity(Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_TEST))
        }
        val arm = Ui.button(this, "Arm a real test lock (5 min)", 340, 40, 20f) {
            if (!store.hasPin()) {
                Toast.makeText(this, "Set a PIN first", Toast.LENGTH_LONG).show()
            } else if (!serviceEnabled()) {
                Toast.makeText(this, "Turn the service on first", Toast.LENGTH_LONG).show()
            } else {
                store.setForceLockUntil(Instant.now().plusSeconds(300))
                store.note("lock", "test lock armed")
                Toast.makeText(
                    this,
                    "Armed. The lock should appear within about 20 seconds, over whatever is on screen.",
                    Toast.LENGTH_LONG,
                ).show()
                status.text = statusText()
            }
        }
        val access = Ui.button(this, "Open Accessibility settings", 340, 40, 20f) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        val notif = Ui.button(this, "Open notification access", 340, 40, 20f) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Throwable) {
                Toast.makeText(this, "Not available on this TV. Use the adb command in the README.", Toast.LENGTH_LONG).show()
            }
        }
        buttons.addView(setPin)
        buttons.addView(test)
        buttons.addView(arm)
        buttons.addView(access)
        buttons.addView(notif)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BACKGROUND)
            addView(content)
        })
        setPin.post { setPin.requestFocus() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        nightRow.checked = store.nightLockEnabled()
        shortsRow.checked = store.shortsGateEnabled()
        bedtimeButton.text = "Bedtime: ${store.bedtime()}"
        status.text = statusText()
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

    /** One clear line: switched off, paused (and until when), locking now, or when it locks next. */
    private fun nightLockText(now: ZonedDateTime): String {
        if (!store.nightLockEnabled()) return "OFF (switch)"
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val pause = Schedule.pause(now.toInstant(), store.state())
        return when {
            pause != null -> {
                val until = pause.until.atZone(ZoneId.systemDefault()).format(hhmm)
                val why = if (pause.kind == PauseKind.OFF_FOR_TODAY) "off for today" else "reminder snooze"
                "ON, but paused until $until ($why)"
            }
            Schedule.inNightWindow(now.toLocalTime(), config) -> "ON, locking now (${config.lockStart} to ${config.lockEnd})"
            else -> "ON, locks at ${config.lockStart}"
        }
    }

    private fun statusText(): String {
        val now = ZonedDateTime.now()
        val clock = now.format(DateTimeFormatter.ofPattern("HH:mm")) + " " + ZoneId.systemDefault().id
        return buildString {
            appendLine("PIN: " + if (store.hasPin()) "set" else "NOT SET (nothing will lock until you set one)")
            appendLine("Service: " + if (serviceEnabled()) "ON" else "OFF (turn it on in Accessibility settings)")
            appendLine("Night lock: " + nightLockText(now))
            appendLine(
                "Shorts gate: " + when {
                    !store.shortsGateEnabled() -> "OFF (switch)"
                    !watcherEnabled() -> "switch ON, but notification access is missing"
                    store.shortsAllowed() ->
                        "ON, Shorts allowed until " +
                            store.shortsAllowedUntil().atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                    else -> "ON"
                },
            )
            appendLine("TV clock: $clock")
            appendLine("Lock: ${config.lockStart} to ${config.lockEnd}   Reminders: ${config.reminders.joinToString(", ")}")
            appendLine()
            appendLine("Last window seen: ${store.readNote("event")}")
            appendLine("Last lock attempt: ${store.readNote("lock")}")
            appendLine("Last reminder: ${store.readNote("banner")}")
            appendLine("Last Shorts gate: ${store.readNote("shorts")}")
            appendLine("Last YouTube reading: ${store.readNote("media")}")
            appendLine("Last night-lock choice: ${store.readNote("unlock")}")
            appendLine("Last switch change: ${store.readNote("setting")}")
            appendLine("Last error: ${store.readNote("error")}")
        }
    }
}
