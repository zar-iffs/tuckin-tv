package my.tuckin.tv.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsTest {

    private val playing = ShortsRule.STATE_PLAYING

    @Test
    fun measuredShortIsDetected() {
        assertTrue(ShortsRule.looksLikeShort(playing, 334))
    }

    @Test
    fun measuredNormalVideoIsNot() {
        assertFalse(ShortsRule.looksLikeShort(playing, 382))
    }

    @Test
    fun onlyPreviousOrOnlyNextIsNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(playing, 334 or 16))
        assertFalse(ShortsRule.looksLikeShort(playing, 334 or 32))
    }

    @Test
    fun pausedBufferingOrNoSessionIsNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(2, 334)) // paused
        assertFalse(ShortsRule.looksLikeShort(6, 334)) // buffering
        assertFalse(ShortsRule.looksLikeShort(-1, 0)) // no session
    }

    @Test
    fun noTransportActionsMeansStillLoadingNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(playing, 0))
        assertFalse(ShortsRule.looksLikeShort(playing, 256)) // seek only
    }

    @Test
    fun trackerWaitsForTheReadingToHold() {
        val t = ShortsTracker(1500)
        assertFalse(t.observe(true, 0))
        assertFalse(t.observe(true, 1000))
        assertTrue(t.observe(true, 1600))
    }

    @Test
    fun trackerResetsWhenTheReadingStops() {
        val t = ShortsTracker(1500)
        assertFalse(t.observe(true, 0))
        assertFalse(t.observe(false, 1000)) // normal video for a moment
        assertFalse(t.observe(true, 1600))
        assertFalse(t.observe(true, 2600))
        assertTrue(t.observe(true, 3200))
    }

    @Test
    fun trackerFiresAgainOnlyAfterAnotherFullWindow() {
        val t = ShortsTracker(1500)
        t.observe(true, 0)
        assertTrue(t.observe(true, 1600))
        assertFalse(t.observe(true, 2000))
        assertFalse(t.observe(true, 3000))
        assertTrue(t.observe(true, 3200))
    }
}
