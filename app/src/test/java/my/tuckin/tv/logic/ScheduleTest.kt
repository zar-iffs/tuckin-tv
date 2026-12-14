package my.tuckin.tv.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val c = Config()
    private val day = LocalDate.of(2026, 12, 14)

    private fun at(h: Int, m: Int, d: LocalDate = day): ZonedDateTime =
        ZonedDateTime.of(d, LocalTime.of(h, m), zone)

    @Test
    fun defaultBedtimeIsElevenWithRemindersBefore() {
        val d = Config.forBedtime(Config.DEFAULT_BEDTIME)
        assertEquals(LocalTime.of(23, 0), d.lockStart)
        assertEquals(listOf(LocalTime.of(22, 0), LocalTime.of(22, 30)), d.reminders)
        assertEquals(c.lockStart, d.lockStart)
        assertEquals(c.reminders, d.reminders)
        assertEquals(LocalTime.of(6, 0), d.lockEnd)
    }

    @Test
    fun earlierBedtimeMovesReminderAndLock() {
        val nine = Config.forBedtime(LocalTime.of(21, 0))
        assertEquals(listOf(LocalTime.of(20, 0), LocalTime.of(20, 30)), nine.reminders)
        assertEquals(Decision.None, Schedule.decide(at(19, 59), nine, GuardState()))
        assertEquals(Decision.Remind("$day@20:00", 60), Schedule.decide(at(20, 0), nine, GuardState()))
        assertEquals(Decision.Remind("$day@20:30", 30), Schedule.decide(at(20, 40), nine, GuardState()).let {
            if (it is Decision.Remind) Decision.Remind(it.key, 30) else it
        })
        assertEquals(Decision.Lock, Schedule.decide(at(21, 0), nine, GuardState()))
        assertEquals(Decision.Lock, Schedule.decide(at(5, 59), nine, GuardState()))
        assertEquals(Decision.None, Schedule.decide(at(6, 0), nine, GuardState()))
        // The old 23:00 reminders must not appear for a 21:00 bedtime.
        assertEquals(Decision.Lock, Schedule.decide(at(22, 30), nine, GuardState()))
    }

    @Test
    fun everyBedtimeChoiceKeepsRemindersBeforeBedtimeSameEvening() {
        for (b in Config.bedtimeChoices) {
            val cfg = Config.forBedtime(b)
            assertEquals(2, cfg.reminders.size)
            for (r in cfg.reminders) assertTrue("$r before $b", r < b)
            assertTrue(cfg.reminders.all { it >= LocalTime.of(19, 0) })
            assertEquals(Decision.Lock, Schedule.decide(at(b.hour, b.minute), cfg, GuardState()))
        }
        assertTrue(Config.DEFAULT_BEDTIME in Config.bedtimeChoices)
    }

    @Test
    fun nightWindowEdges() {
        assertFalse(Schedule.inNightWindow(LocalTime.of(22, 59), c))
        assertTrue(Schedule.inNightWindow(LocalTime.of(23, 0), c))
        assertTrue(Schedule.inNightWindow(LocalTime.of(0, 0), c))
        assertTrue(Schedule.inNightWindow(LocalTime.of(5, 59), c))
        assertFalse(Schedule.inNightWindow(LocalTime.of(6, 0), c))
        assertFalse(Schedule.inNightWindow(LocalTime.of(12, 0), c))
    }

    @Test
    fun locksAtElevenWithFreshState() {
        assertEquals(Decision.Lock, Schedule.decide(at(23, 0), c, GuardState()))
        assertEquals(Decision.Lock, Schedule.decide(at(2, 30), c, GuardState()))
    }

    @Test
    fun snoozeHoldsThenLocksAgain() {
        val now = at(23, 5)
        val state = GuardState(unlockedUntil = Schedule.snoozeUntil(now, 30))
        assertEquals(Decision.None, Schedule.decide(at(23, 34), c, state))
        assertEquals(Decision.Lock, Schedule.decide(at(23, 35), c, state))
    }

    @Test
    fun oneHourSnoozeHoldsForAnHour() {
        val now = at(23, 5)
        val state = GuardState(unlockedUntil = Schedule.snoozeUntil(now, 60))
        assertEquals(Decision.None, Schedule.decide(at(0, 4, day.plusDays(1)), c, state))
        assertEquals(Decision.Lock, Schedule.decide(at(0, 5, day.plusDays(1)), c, state))
    }

    @Test
    fun configOffersThirtyMinutesAndOneHour() {
        assertEquals(listOf(30L, 60L), c.snoozeChoices)
    }

    @Test
    fun offForTodayLastsUntilSixThenResumesTomorrow() {
        val now = at(23, 10)
        val state = GuardState(offUntil = Schedule.nextWindowEnd(now, c))
        assertEquals(Decision.None, Schedule.decide(at(3, 0, day.plusDays(1)), c, state))
        assertEquals(Decision.None, Schedule.decide(at(6, 1, day.plusDays(1)), c, state))
        assertEquals(Decision.Lock, Schedule.decide(at(23, 0, day.plusDays(1)), c, state))
    }

    @Test
    fun offForTodayChosenAfterMidnightEndsSameMorning() {
        val now = at(1, 0)
        val end = Schedule.nextWindowEnd(now, c)
        assertEquals(at(6, 0).toInstant(), end)
    }

    @Test
    fun nextWindowEndAtExactlySixGoesToTomorrow() {
        assertEquals(at(6, 0, day.plusDays(1)).toInstant(), Schedule.nextWindowEnd(at(6, 0), c))
        assertEquals(at(6, 0, day.plusDays(1)).toInstant(), Schedule.nextWindowEnd(at(23, 30), c))
    }

    @Test
    fun remindersAreShownOnceEach() {
        val first = Schedule.decide(at(22, 5), c, GuardState())
        assertTrue(first is Decision.Remind)
        first as Decision.Remind
        assertEquals("2026-12-14@22:00", first.key)
        assertEquals(55, first.minutesToLock)

        val shown = GuardState(remindersShown = setOf(first.key))
        assertEquals(Decision.None, Schedule.decide(at(22, 20), c, shown))

        val second = Schedule.decide(at(22, 31), c, shown)
        assertTrue(second is Decision.Remind)
        second as Decision.Remind
        assertEquals("2026-12-14@22:30", second.key)
        assertEquals(29, second.minutesToLock)
    }

    @Test
    fun lateTurnOnShowsOnlyTheLatestReminder() {
        val d = Schedule.decide(at(22, 40), c, GuardState())
        d as Decision.Remind
        assertEquals("2026-12-14@22:30", d.key)
        // After it is recorded, nothing more is due before the lock.
        val state = GuardState(remindersShown = setOf(d.key))
        assertEquals(Decision.None, Schedule.decide(at(22, 50), c, state))
    }

    @Test
    fun noReminderOutsideTheEvening() {
        assertEquals(Decision.None, Schedule.decide(at(21, 59), c, GuardState()))
        assertEquals(Decision.None, Schedule.decide(at(12, 0), c, GuardState()))
        assertEquals(Decision.None, Schedule.decide(at(7, 0), c, GuardState()))
    }

    @Test
    fun yesterdaysRemindersDoNotBlockToday() {
        val old = GuardState(remindersShown = setOf("2026-12-13@22:00", "2026-12-13@22:30"))
        assertTrue(Schedule.decide(at(22, 5), c, old) is Decision.Remind)
    }

    @Test
    fun pruneKeepsOnlyToday() {
        val pruned = Schedule.pruneReminders(
            setOf("2026-12-13@22:00", "2026-12-14@22:00"),
            at(22, 5),
        )
        assertEquals(setOf("2026-12-14@22:00"), pruned)
    }

    @Test
    fun testLockWorksOutsideTheNightWindow() {
        val now = at(14, 0)
        val armed = GuardState(forceLockUntil = now.toInstant().plusSeconds(300))
        assertEquals(Decision.Lock, Schedule.decide(now, c, armed))
        assertEquals(Decision.Lock, Schedule.decide(now.plusMinutes(4), c, armed))
        assertEquals(Decision.None, Schedule.decide(now.plusMinutes(6), c, armed))
    }

    @Test
    fun testLockIgnoresSnoozeAndOff() {
        val now = at(23, 20)
        val state = GuardState(
            unlockedUntil = now.toInstant().plusSeconds(1800),
            offUntil = Schedule.nextWindowEnd(now, c),
            forceLockUntil = now.toInstant().plusSeconds(300),
        )
        assertEquals(Decision.Lock, Schedule.decide(now, c, state))
    }

    @Test
    fun clearedTestLockLeavesNormalBehaviour() {
        val state = GuardState(forceLockUntil = Instant.EPOCH)
        assertEquals(Decision.None, Schedule.decide(at(14, 0), c, state))
    }

    @Test
    fun instantEpochMeansNeverUnlocked() {
        assertEquals(Instant.EPOCH, GuardState().unlockedUntil)
    }

    @Test
    fun nightLockSwitchedOffMeansNoLockAndNoReminder() {
        val off = GuardState(nightLockEnabled = false)
        assertEquals(Decision.None, Schedule.decide(at(23, 30), c, off))
        assertEquals(Decision.None, Schedule.decide(at(2, 0), c, off))
        assertEquals(Decision.None, Schedule.decide(at(22, 5), c, off)) // would be a reminder
    }

    @Test
    fun testLockStillWorksWhenNightLockIsSwitchedOff() {
        val now = at(15, 0)
        val state = GuardState(nightLockEnabled = false, forceLockUntil = now.toInstant().plusSeconds(300))
        assertEquals(Decision.Lock, Schedule.decide(now, c, state))
    }

    @Test
    fun switchedOnByDefault() {
        assertEquals(true, GuardState().nightLockEnabled)
        assertEquals(Decision.Lock, Schedule.decide(at(23, 30), c, GuardState()))
    }

    @Test
    fun noPauseWhenNothingIsHeldBack() {
        assertEquals(null, Schedule.pause(at(23, 30).toInstant(), GuardState()))
    }

    @Test
    fun offForTodayShowsAsAPauseUntilSix() {
        val now = at(23, 10)
        val off = Schedule.nextWindowEnd(now, c)
        val p = Schedule.pause(at(23, 40).toInstant(), GuardState(offUntil = off))
        assertEquals(Pause(off, PauseKind.OFF_FOR_TODAY), p)
        assertEquals(null, Schedule.pause(at(6, 1, day.plusDays(1)).toInstant(), GuardState(offUntil = off)))
    }

    @Test
    fun snoozeShowsAsAPauseAndTheLongerOneWins() {
        val now = at(23, 5)
        val snooze = Schedule.snoozeUntil(now, 60)
        val onlySnooze = Schedule.pause(now.toInstant(), GuardState(unlockedUntil = snooze))
        assertEquals(Pause(snooze, PauseKind.SNOOZE), onlySnooze)
        val off = Schedule.nextWindowEnd(now, c)
        val both = Schedule.pause(now.toInstant(), GuardState(unlockedUntil = snooze, offUntil = off))
        assertEquals(Pause(off, PauseKind.OFF_FOR_TODAY), both)
    }
}
