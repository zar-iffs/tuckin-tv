package my.tuckin.tv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.Decision
import my.tuckin.tv.logic.EventLog
import my.tuckin.tv.logic.Schedule
import java.time.ZonedDateTime

/**
 * Watches which window is in front and, during the night window, puts the PIN screen on top.
 * It also shows the reminders (60 and 30 minutes before bedtime). It reads no screen content (no content access).
 *
 * If anything here fails, the failure is noted for the setup screen and the TV is left usable.
 */
class TuckInService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val config: Config get() = store.config()
    private lateinit var store: Store
    private var lastLaunchAt = 0L
    private var lastShortsAt = 0L
    private var lastFront: String? = null

    private val tick = object : Runnable {
        override fun run() {
            evaluate(null)
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            evaluate(null)
        }
    }

    override fun onServiceConnected() {
        store = Store(this)
        store.note("service", "connected")
        instance = this
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (isIgnored(pkg)) return
        lastFront = pkg
        store.note("event", pkg)
        evaluate(pkg)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(screenOn)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    /**
     * Back on the Shorts PIN screen: close the paused Short instead of going Home, so reopening
     * YouTube does not resume the same Short and trigger the gate again. Only done if YouTube was
     * the app underneath.
     */
    private fun leaveShort() {
        val front = lastFront
        if (front == null || front !in config.shortsPackages) return
        // Two presses: a Short opened from the Shorts tab needs both to reach YouTube home. One opened
        // from a home row is already there after the first, where the second only moves to the side menu.
        for (press in 0..1) {
            handler.postDelayed({
                try {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    store.note("shorts", "Back pressed on the PIN screen: left the Short")
                } catch (t: Throwable) {
                    store.note("error", "leave Short failed: ${t.javaClass.simpleName}")
                }
            }, LEAVE_DELAY_MS + press * SECOND_BACK_MS)
        }
    }

    private fun isIgnored(pkg: String): Boolean =
        pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg.contains("dream", ignoreCase = true) ||
            pkg.contains("screensaver", ignoreCase = true)

    private fun evaluate(frontPackage: String?) {
        try {
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!power.isInteractive) return
            if (!store.hasPin()) return // no PIN set yet, so nothing can be locked

            val now = ZonedDateTime.now()
            when (val decision = Schedule.decide(now, config, store.state())) {
                is Decision.None -> Unit
                is Decision.Remind -> {
                    val shown = Schedule.pruneReminders(store.state().remindersShown, now) + decision.key
                    store.setReminders(shown)
                    val mins = decision.minutesToLock
                    showBanner(
                        getString(R.string.reminder_title, config.lockStart.toString()),
                        resources.getQuantityString(R.plurals.reminder_left, mins.toInt(), mins.toInt()),
                    )
                }
                is Decision.Lock -> lockNow(frontPackage)
            }
        } catch (t: Throwable) {
            store.note("error", "${t.javaClass.simpleName}: ${t.message}")
            store.event("${EventLog.PROBLEM_PREFIX}something went wrong (open Details)")
        }
    }

    /** Called by [MediaWatcher] on the main thread: put the Shorts PIN screen over YouTube. */
    private fun shortsGate(info: String) {
        try {
            if (!store.hasPin() || !store.shortsGateEnabled() || store.shortsAllowed()) return
            if (PinActivity.visible) return
            // At night the night lock owns the screen; it pauses and covers YouTube too.
            if (Schedule.decide(ZonedDateTime.now(), config, store.state()) is Decision.Lock) return
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastShortsAt < MIN_RELAUNCH_MS) return
            lastShortsAt = nowMs

            val intent = Intent(this, PinActivity::class.java)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SHORTS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            store.note("shorts", "PIN screen requested ($info)")
            store.event("Shorts blocked")
            handler.postDelayed({
                if (!PinActivity.visible) {
                    store.note("shorts", "PIN screen requested but did not appear (blocked?)")
                    store.event("${EventLog.PROBLEM_PREFIX}the Shorts PIN screen did not appear")
                }
            }, 2500)
        } catch (t: Throwable) {
            store.note("shorts", "launch FAILED: ${t.javaClass.simpleName}: ${t.message}")
            store.event("${EventLog.PROBLEM_PREFIX}the Shorts PIN screen could not open")
        }
    }

    private fun lockNow(frontPackage: String?) {
        // A Shorts PIN screen does not stop the night lock from taking over.
        if (PinActivity.visible && PinActivity.currentMode != PinActivity.MODE_SHORTS) return
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastLaunchAt < MIN_RELAUNCH_MS) return
        lastLaunchAt = nowMs

        pauseMedia()
        try {
            val intent = Intent(this, PinActivity::class.java)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_LOCK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            store.note("lock", "launch requested (front: ${frontPackage ?: "tick"})")
            store.event("Night lock came on")
            handler.postDelayed({
                if (!PinActivity.visible) {
                    store.note("lock", "launch requested but screen did not appear (blocked?)")
                    store.event("${EventLog.PROBLEM_PREFIX}the night lock screen did not appear")
                }
            }, 2500)
        } catch (t: Throwable) {
            store.note("lock", "launch FAILED: ${t.javaClass.simpleName}: ${t.message}")
            store.event("${EventLog.PROBLEM_PREFIX}the night lock screen could not open")
        }
    }

    private fun pauseMedia() {
        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        } catch (_: Throwable) {
        }
    }

    /**
     * A card at the top of the screen for a few seconds: the sleepy TV and two short lines. All sizes are
     * in dp/sp, so it keeps the same proportions on every TV. Falls back to a Toast.
     */
    private fun showBanner(title: String, detail: String) {
        val text = "$title. $detail."
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = bannerView(title, detail)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = Ui.dp(this@TuckInService, 24)
            }
            wm.addView(view, lp)
            store.note("banner", text)
            store.event("Reminder shown")
            handler.postDelayed({
                try {
                    wm.removeView(view)
                } catch (_: Exception) {
                }
            }, BANNER_MS)
        } catch (t: Throwable) {
            store.note("banner", "overlay failed (${t.javaClass.simpleName}), used toast")
            store.event("Reminder shown")
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun bannerView(title: String, detail: String): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 18), Ui.dp(context, 14), Ui.dp(context, 30), Ui.dp(context, 14))
            background = GradientDrawable().apply {
                setColor(0xF2161B22.toInt())
                cornerRadius = Ui.dp(context, 18).toFloat()
            }
        }
        card.addView(ImageView(this).apply { setImageResource(R.drawable.icon_mark) })
        val lines = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 16), 0, 0, 0)
        }
        lines.addView(Ui.text(this, title, 21f).apply { typeface = resources.getFont(R.font.poppins_bold) })
        lines.addView(Ui.text(this, detail, 17f, 0xFFF2C879.toInt()))
        card.addView(lines)
        return card
    }

    companion object {
        @Volatile
        private var instance: TuckInService? = null

        /** Used by [MediaWatcher] (same process, main thread). False if this service is not running. */
        fun showShortsGate(info: String): Boolean {
            val s = instance ?: return false
            s.shortsGate(info)
            return true
        }

        /** Called by the Shorts PIN screen when a parent presses Back. */
        fun leaveShort(): Boolean {
            val s = instance ?: return false
            s.leaveShort()
            return true
        }

        private const val LEAVE_DELAY_MS = 400L
        private const val SECOND_BACK_MS = 800L
        private const val TICK_MS = 20_000L
        private const val MIN_RELAUNCH_MS = 2_000L
        private const val BANNER_MS = 12_000L
    }
}
