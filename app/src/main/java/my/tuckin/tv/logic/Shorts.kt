package my.tuckin.tv.logic

/**
 * How a YouTube Short is told apart from a normal video, without reading the screen.
 *
 * Measured on this TV (YouTube TV app, "starboard" media session), both while playing:
 *   Short:         actions = 334  (play, pause, rewind, fast-forward, seek)
 *   Normal video:  actions = 382  (the same, plus skip-to-previous 16 and skip-to-next 32)
 * So a playing session that offers neither previous nor next is treated as a Short.
 * A wrong guess only shows the PIN screen on a normal video; it never blocks anything for good.
 */
object ShortsRule {
    const val STATE_PLAYING = 3

    const val ACTION_PAUSE = 2L
    const val ACTION_PLAY = 4L
    const val ACTION_SKIP_PREVIOUS = 16L
    const val ACTION_SKIP_NEXT = 32L

    /** How long the "looks like a Short" reading must hold before the PIN screen appears. */
    const val DEBOUNCE_MS = 1_500L

    fun looksLikeShort(playbackState: Int, actions: Long): Boolean {
        if (playbackState != STATE_PLAYING) return false
        // A session that reports no transport actions at all is still loading: do not guess.
        if (actions and (ACTION_PLAY or ACTION_PAUSE) == 0L) return false
        return actions and (ACTION_SKIP_PREVIOUS or ACTION_SKIP_NEXT) == 0L
    }
}

/**
 * Asks for the same reading several times in a row before acting, so a session that is
 * still loading for a moment does not pop the PIN screen over a normal video.
 */
class ShortsTracker(private val debounceMs: Long = ShortsRule.DEBOUNCE_MS) {
    private var since = -1L

    /** Returns true once the reading has held for [debounceMs]; then starts counting again. */
    fun observe(candidate: Boolean, nowMs: Long): Boolean {
        if (!candidate) {
            since = -1L
            return false
        }
        if (since < 0) {
            since = nowMs
            return false
        }
        if (nowMs - since >= debounceMs) {
            since = nowMs
            return true
        }
        return false
    }
}
