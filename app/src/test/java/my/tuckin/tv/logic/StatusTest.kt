package my.tuckin.tv.logic

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class StatusTest {

    private fun problems(pin: Boolean = true, service: Boolean = true, shorts: Boolean = true, notif: Boolean = true) =
        Health.problems(pinSet = pin, serviceOn = service, shortsGateOn = shorts, notificationAccess = notif)

    @Test fun healthySetupHasNoProblemsAndSaysAllSet() {
        val p = problems()
        assertTrue(p.isEmpty())
        val s = Health.summary(p, nightLockOn = true, shortsGateOn = true)
        assertEquals(Health.Level.OK, s.level)
        assertEquals("All set. Tuck-In TV is watching.", s.text)
    }

    @Test fun missingPinNeedsAttention() {
        val p = problems(pin = false)
        assertEquals(listOf("PIN"), p.map { it.label })
        assertEquals(Health.Level.ATTENTION, Health.summary(p, true, true).level)
    }

    @Test fun serviceOffPointsToAccessibilitySettings() {
        val p = problems(service = false)
        assertEquals("Service", p.single().label)
        assertTrue(p.single().text.contains("Open Accessibility settings"))
    }

    @Test fun missingNotificationAccessOnlyMattersWhileShortsGateIsOn() {
        assertTrue(problems(notif = false, shorts = false).isEmpty())
        val p = problems(notif = false, shorts = true)
        assertEquals("Shorts gate", p.single().label)
        assertTrue(p.single().text.contains("Open notification access"))
    }

    @Test fun severalProblemsAreAllListed() {
        assertEquals(listOf("PIN", "Service", "Shorts gate"), problems(false, false, true, false).map { it.label })
    }

    @Test fun bothSwitchesOffIsPausedNotAllSet() {
        val s = Health.summary(emptyList(), nightLockOn = false, shortsGateOn = false)
        assertEquals(Health.Level.PAUSED, s.level)
    }

    @Test fun oneSwitchOffStillSaysAllSet() {
        assertEquals(Health.Level.OK, Health.summary(emptyList(), nightLockOn = false, shortsGateOn = true).level)
        assertEquals(Health.Level.OK, Health.summary(emptyList(), nightLockOn = true, shortsGateOn = false).level)
    }
}

class EventLogTest {

    private val kl = ZoneId.of("Asia/Kuala_Lumpur")

    @Test fun newestComesFirstAndOnlyFiveAreKept() {
        var list = emptyList<EventLog.Entry>()
        for (i in 1..8) list = EventLog.add(list, i.toLong(), "event $i")
        assertEquals(5, list.size)
        assertEquals("event 8", list.first().text)
        assertEquals("event 4", list.last().text)
    }

    @Test fun sameTextTwiceInARowOnlyRefreshesTheTime() {
        var list = EventLog.add(emptyList(), 1, "Shorts blocked")
        list = EventLog.add(list, 2, "Reminder shown")
        list = EventLog.add(list, 3, "Reminder shown")
        assertEquals(listOf("Reminder shown", "Shorts blocked"), list.map { it.text })
        assertEquals(3L, list.first().epochSecond)
    }

    @Test fun sameTextAfterAnotherEventIsKept() {
        var list = EventLog.add(emptyList(), 1, "Reminder shown")
        list = EventLog.add(list, 2, "Shorts blocked")
        list = EventLog.add(list, 3, "Reminder shown")
        assertEquals(3, list.size)
    }

    @Test fun encodeAndParseRoundTrip() {
        val list = EventLog.add(EventLog.add(emptyList(), 100, "Bedtime set to 22:30"), 200, "Night lock came on")
        assertEquals(list, EventLog.parse(EventLog.encode(list)))
    }

    @Test fun parseIgnoresGarbageAndEmptyInput() {
        assertTrue(EventLog.parse(null).isEmpty())
        assertTrue(EventLog.parse("").isEmpty())
        assertEquals(1, EventLog.parse("nonsense\n12|ok\nx|bad").size)
    }

    @Test fun separatorsInTextCannotBreakTheFormat() {
        val list = EventLog.add(emptyList(), 5, "a|b\nc")
        assertEquals(list, EventLog.parse(EventLog.encode(list)))
        assertEquals("a b c", list.single().text)
    }

    @Test fun blankTextIsIgnored() {
        assertTrue(EventLog.add(emptyList(), 1, "  ").isEmpty())
    }

    @Test fun whenLabelShowsTimeTodayYesterdayAndDate() {
        val now = ZonedDateTime.of(2026, 12, 16, 22, 30, 0, 0, kl)
        fun at(day: Int, h: Int, m: Int) = EventLog.Entry(ZonedDateTime.of(2026, 12, day, h, m, 0, 0, kl).toEpochSecond(), "x")
        assertEquals("22:05", EventLog.whenLabel(at(16, 22, 5), now))
        assertEquals("Yesterday 21:14", EventLog.whenLabel(at(15, 21, 14), now))
        assertEquals("12 Dec 06:00", EventLog.whenLabel(at(12, 6, 0), now))
    }

    @Test fun problemEntriesAreRecognised() {
        assertTrue(EventLog.isProblem(EventLog.Entry(1, EventLog.PROBLEM_PREFIX + "the lock did not appear")))
        assertEquals(false, EventLog.isProblem(EventLog.Entry(1, "Reminder shown")))
    }
}
