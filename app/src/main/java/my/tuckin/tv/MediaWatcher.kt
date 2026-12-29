package my.tuckin.tv

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.os.SystemClock
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.ShortsRule
import my.tuckin.tv.logic.ShortsTracker

/**
 * Watches what YouTube reports as "now playing" (state and which buttons it offers).
 * It is a notification listener only because Android requires that permission to see media
 * sessions; it never reads a notification and never sees the screen.
 *
 * When the session looks like a Short and no PIN was entered recently, it pauses it and asks
 * the accessibility service to show the PIN screen (that service is allowed to open it over an app).
 */
class MediaWatcher : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val config = Config()
    private val tracker = ShortsTracker()
    private var store: Store? = null
    private var manager: MediaSessionManager? = null
    private var lastMedia = ""

    private val component get() = ComponentName(this, MediaWatcher::class.java)

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { poll() }

    private val pollLoop = object : Runnable {
        override fun run() {
            poll()
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onListenerConnected() {
        val s = Store(this)
        store = s
        try {
            val m = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager = m
            m.addOnActiveSessionsChangedListener(sessionsChanged, component)
            s.note("shorts", "watcher connected")
        } catch (t: Throwable) {
            s.note("shorts", "watcher FAILED to start: ${t.javaClass.simpleName}: ${t.message}")
        }
        handler.removeCallbacks(pollLoop)
        handler.post(pollLoop)
    }

    override fun onListenerDisconnected() {
        stopWatching()
        store?.note("shorts", "watcher disconnected")
    }

    override fun onDestroy() {
        stopWatching()
        super.onDestroy()
    }

    private fun stopWatching() {
        handler.removeCallbacksAndMessages(null)
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsChanged)
        } catch (_: Throwable) {
        }
    }

    private fun poll() {
        val s = store ?: return
        try {
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!power.isInteractive || !s.hasPin()) {
                tracker.observe(false, SystemClock.elapsedRealtime())
                return
            }
            val controllers = manager?.getActiveSessions(component) ?: return
            val yt = controllers.firstOrNull { it.packageName in config.shortsPackages }
            val state = yt?.playbackState
            val code = state?.state ?: -1
            val actions = state?.actions ?: 0L
            val duration = yt?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            remember(s, yt, code, actions)

            val candidate = yt != null && s.shortsGateEnabled() && !s.shortsAllowed() &&
                ShortsRule.looksLikeShort(code, actions, duration)
            if (tracker.observe(candidate, SystemClock.elapsedRealtime()) && yt != null) {
                gate(s, yt, code, actions)
            }
        } catch (t: Throwable) {
            s.note("error", "watcher: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /** Keeps the latest YouTube reading for the setup screen, but only writes when it changes. */
    private fun remember(s: Store, yt: MediaController?, code: Int, actions: Long) {
        val text = if (yt == null) {
            "no YouTube session"
        } else {
            val hasTitle = !yt.metadata?.getString("android.media.metadata.TITLE").isNullOrBlank()
            "state=$code actions=$actions title=${if (hasTitle) "yes" else "none"} " +
                "prev/next=${if (actions and (ShortsRule.ACTION_SKIP_PREVIOUS or ShortsRule.ACTION_SKIP_NEXT) != 0L) "yes" else "no"}"
        }
        if (text != lastMedia) {
            lastMedia = text
            s.note("media", text)
        }
    }

    private fun gate(s: Store, yt: MediaController, code: Int, actions: Long) {
        try {
            yt.transportControls.pause()
        } catch (_: Throwable) {
        }
        val info = "state=$code actions=$actions"
        val shown = TuckInService.showShortsGate(info)
        if (!shown) {
            s.note("shorts", "wanted the PIN screen but the accessibility service is not running ($info)")
        }
    }

    companion object {
        private const val POLL_MS = 1_000L
    }
}
