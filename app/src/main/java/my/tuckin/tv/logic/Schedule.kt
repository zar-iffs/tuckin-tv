package my.tuckin.tv.logic

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** What the guard remembers between checks. */
data class GuardState(
    /** After a correct PIN with "remind me later": no lock until this moment. */
    val unlockedUntil: Instant = Instant.EPOCH,
    /** After a correct PIN with "off for today": no lock until this moment. */
    val offUntil: Instant = Instant.EPOCH,
    /** Reminders already shown, as "yyyy-MM-dd@HH:mm". */
    val remindersShown: Set<String> = emptySet(),
    /** Set by the setup screen's "arm a test lock": locks regardless of the clock until this moment. */
    val forceLockUntil: Instant = Instant.EPOCH,
    /** The "Night lock" switch on the setup screen. Off means no reminders and no night lock. */
    val nightLockEnabled: Boolean = true,
)

enum class PauseKind { OFF_FOR_TODAY, SNOOZE }

/** The night lock is held back until [until], either by "Off for today" or by a "remind me later". */
data class Pause(val until: Instant, val kind: PauseKind)

sealed class Decision {
    object None : Decision()

    /** Show a reminder banner; [key] must be stored in [GuardState.remindersShown]. */
    data class Remind(val key: String, val minutesToLock: Long) : Decision()

    object Lock : Decision()
}

object Schedule {

    /** True from [Config.lockStart] to [Config.lockEnd], across midnight. */
    fun inNightWindow(t: LocalTime, c: Config): Boolean =
        if (c.lockStart <= c.lockEnd) {
            t >= c.lockStart && t < c.lockEnd
        } else {
            t >= c.lockStart || t < c.lockEnd
        }

    fun decide(now: ZonedDateTime, c: Config, s: GuardState): Decision {
        val t = now.toLocalTime()
        val instant = now.toInstant()

        // A test lock ignores the clock and any snooze, until a correct PIN clears it or it runs out.
        if (instant < s.forceLockUntil) return Decision.Lock

        // Switched off on the setup screen: no reminders and no night lock.
        if (!s.nightLockEnabled) return Decision.None

        if (inNightWindow(t, c)) {
            return if (instant < s.offUntil || instant < s.unlockedUntil) Decision.None else Decision.Lock
        }

        // Outside the night window: show the latest reminder that is due and not shown yet.
        val due = c.reminders.filter { it <= t && t < c.lockStart }.sortedDescending()
        val latest = due.firstOrNull() ?: return Decision.None
        val key = "${now.toLocalDate()}@$latest"
        if (key in s.remindersShown) return Decision.None
        val minutes = Duration.between(t, c.lockStart).toMinutes()
        return Decision.Remind(key, minutes)
    }

    /** The next time the night window ends, strictly after [now]. */
    fun nextWindowEnd(now: ZonedDateTime, c: Config): Instant {
        var end = now.with(c.lockEnd)
        if (!end.isAfter(now)) end = end.plusDays(1)
        return end.toInstant()
    }

    /** Which pause (if any) is holding the night lock back right now; shown on the setup screen. */
    fun pause(now: Instant, s: GuardState): Pause? {
        val off = if (s.offUntil.isAfter(now)) s.offUntil else null
        val snooze = if (s.unlockedUntil.isAfter(now)) s.unlockedUntil else null
        return when {
            off != null && (snooze == null || off >= snooze) -> Pause(off, PauseKind.OFF_FOR_TODAY)
            snooze != null -> Pause(snooze, PauseKind.SNOOZE)
            else -> null
        }
    }

    fun snoozeUntil(now: ZonedDateTime, minutes: Long): Instant =
        now.toInstant().plus(Duration.ofMinutes(minutes))

    /** Drop remembered reminders from earlier days so the stored set stays small. */
    fun pruneReminders(shown: Set<String>, now: ZonedDateTime): Set<String> {
        val prefix = now.toLocalDate().toString()
        return shown.filter { it.startsWith(prefix) }.toSet()
    }
}
