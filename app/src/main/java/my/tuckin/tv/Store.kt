package my.tuckin.tv

import android.content.Context
import android.content.SharedPreferences
import my.tuckin.tv.logic.GuardState
import my.tuckin.tv.logic.PinHasher
import my.tuckin.tv.logic.PinPolicy
import my.tuckin.tv.logic.Config
import my.tuckin.tv.logic.EventLog
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Small wrapper over SharedPreferences. Holds the hashed PIN, the guard state and a few notes. */
class Store(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("tuckin", Context.MODE_PRIVATE)

    // ---- PIN -------------------------------------------------------------------------------

    fun hasPin(): Boolean = p.contains(K_HASH) && p.contains(K_SALT)

    fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        p.edit()
            .putString(K_SALT, PinHasher.encode(salt))
            .putString(K_HASH, PinHasher.encode(PinHasher.hash(pin, salt)))
            .putInt(K_FAILS, 0)
            .putLong(K_LOCKED_UNTIL, 0)
            .apply()
    }

    fun checkPin(pin: String): Boolean {
        val salt = p.getString(K_SALT, null) ?: return false
        val hash = p.getString(K_HASH, null) ?: return false
        return PinHasher.verify(pin, PinHasher.decode(salt), PinHasher.decode(hash))
    }

    /** Seconds left of a "too many wrong PINs" lock-out, or 0. */
    fun lockoutSecondsLeft(now: Instant = Instant.now()): Long {
        val until = p.getLong(K_LOCKED_UNTIL, 0)
        return (until - now.epochSecond).coerceAtLeast(0)
    }

    fun recordWrongPin(now: Instant = Instant.now()) {
        val fails = p.getInt(K_FAILS, 0) + 1
        val wait = PinPolicy.lockoutSeconds(fails)
        p.edit()
            .putInt(K_FAILS, fails)
            .putLong(K_LOCKED_UNTIL, if (wait > 0) now.epochSecond + wait else 0)
            .apply()
    }

    fun recordRightPin() {
        p.edit().putInt(K_FAILS, 0).putLong(K_LOCKED_UNTIL, 0).apply()
    }

    // ---- Guard state -----------------------------------------------------------------------

    fun state(): GuardState = GuardState(
        unlockedUntil = Instant.ofEpochSecond(p.getLong(K_UNLOCKED_UNTIL, 0)),
        offUntil = Instant.ofEpochSecond(p.getLong(K_OFF_UNTIL, 0)),
        remindersShown = p.getStringSet(K_REMINDERS, emptySet())?.toSet() ?: emptySet(),
        forceLockUntil = Instant.ofEpochSecond(p.getLong(K_FORCE_UNTIL, 0)),
        nightLockEnabled = nightLockEnabled(),
    )

    /** The two switches on the setup screen. Both are on unless a parent turned them off. */
    fun nightLockEnabled(): Boolean = p.getBoolean(K_NIGHT_ON, true)

    fun setNightLockEnabled(on: Boolean) {
        p.edit().putBoolean(K_NIGHT_ON, on).apply()
    }

    fun shortsGateEnabled(): Boolean = p.getBoolean(K_SHORTS_ON, true)

    fun setShortsGateEnabled(on: Boolean) {
        p.edit().putBoolean(K_SHORTS_ON, on).apply()
    }

    /** The bedtime a parent picked (one of [Config.bedtimeChoices]); 23:00 until then. */
    fun bedtime(): LocalTime {
        val saved = LocalTime.ofSecondOfDay(p.getInt(K_BEDTIME, Config.DEFAULT_BEDTIME.toSecondOfDay()).toLong().coerceIn(0L, 86399L))
        return if (saved in Config.bedtimeChoices) saved else Config.DEFAULT_BEDTIME
    }

    fun setBedtime(t: LocalTime) {
        p.edit().putInt(K_BEDTIME, t.toSecondOfDay()).apply()
    }

    fun config(): Config = Config.forBedtime(bedtime())

    fun setForceLockUntil(t: Instant) {
        p.edit().putLong(K_FORCE_UNTIL, t.epochSecond).apply()
    }

    fun setUnlockedUntil(t: Instant) {
        p.edit().putLong(K_UNLOCKED_UNTIL, t.epochSecond).apply()
    }

    fun setOffUntil(t: Instant) {
        p.edit().putLong(K_OFF_UNTIL, t.epochSecond).apply()
    }

    /** Shorts are allowed (no PIN screen) until this moment. */
    fun shortsAllowed(now: Instant = Instant.now()): Boolean =
        Instant.ofEpochSecond(p.getLong(K_SHORTS_UNTIL, 0)).isAfter(now)

    fun shortsAllowedUntil(): Instant = Instant.ofEpochSecond(p.getLong(K_SHORTS_UNTIL, 0))

    fun setShortsUntil(t: Instant) {
        p.edit().putLong(K_SHORTS_UNTIL, t.epochSecond).apply()
    }

    fun setReminders(keys: Set<String>) {
        p.edit().putStringSet(K_REMINDERS, HashSet(keys)).apply()
    }

    // ---- Diagnostics shown on the setup screen ----------------------------------------------

    fun note(key: String, text: String) {
        val stamp = ZonedDateTime.now().format(STAMP)
        p.edit().putString("note_$key", "$stamp  $text").apply()
    }

    fun readNote(key: String): String = p.getString("note_$key", null) ?: "none yet"

    // ---- "Recent" list shown to parents -----------------------------------------------------

    /** Adds a plain-words entry to the Recent list (see [EventLog]). */
    @Synchronized
    fun event(text: String) {
        val list = EventLog.add(EventLog.parse(p.getString(K_EVENTS, null)), Instant.now().epochSecond, text)
        p.edit().putString(K_EVENTS, EventLog.encode(list)).apply()
    }

    fun recentEvents(max: Int = 3): List<EventLog.Entry> =
        EventLog.parse(p.getString(K_EVENTS, null)).take(max)


    companion object {
        private const val K_HASH = "pin_hash"
        private const val K_SALT = "pin_salt"
        private const val K_FAILS = "fails"
        private const val K_LOCKED_UNTIL = "locked_until"
        private const val K_UNLOCKED_UNTIL = "unlocked_until"
        private const val K_OFF_UNTIL = "off_until"
        private const val K_REMINDERS = "reminders_shown"
        private const val K_FORCE_UNTIL = "force_until"
        private const val K_SHORTS_UNTIL = "shorts_until"
        private const val K_NIGHT_ON = "night_lock_on"
        private const val K_SHORTS_ON = "shorts_gate_on"
        private const val K_BEDTIME = "bedtime_sec"
        private const val K_EVENTS = "recent_events"
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM HH:mm:ss")
    }
}
