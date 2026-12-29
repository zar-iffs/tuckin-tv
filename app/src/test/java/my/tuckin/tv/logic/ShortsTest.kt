package my.tuckin.tv.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsTest {

    private val playing = ShortsRule.STATE_PLAYING
    private val short = 120_641L // measured Short

    @Test
    fun measuredShortIsDetected() {
        assertTrue(ShortsRule.looksLikeShort(playing, 334, short))
    }

    @Test
    fun measuredNormalVideoIsNot() {
        assertFalse(ShortsRule.looksLikeShort(playing, 382, short))
    }

    @Test
    fun onlyPreviousOrOnlyNextIsNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(playing, 334 or 16, short))
        assertFalse(ShortsRule.looksLikeShort(playing, 334 or 32, short))
    }

    @Test
    fun pausedBufferingOrNoSessionIsNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(2, 334, short)) // paused
        assertFalse(ShortsRule.looksLikeShort(6, 334, short)) // buffering
        assertFalse(ShortsRule.looksLikeShort(-1, 0, short)) // no session
    }

    @Test
    fun noTransportActionsMeansStillLoadingNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(playing, 0, short))
        assertFalse(ShortsRule.looksLikeShort(playing, 256, short)) // seek only
    }

    @Test
    fun measuredHomeScreenPreviewIsNotAShort() {
        // Same actions as a Short, no title, but it reports the full video's 68 minutes.
        assertFalse(ShortsRule.looksLikeShort(playing, 334, 4_081_461))
    }

    @Test
    fun shortsUpToThreeMinutesAreDetected() {
        assertTrue(ShortsRule.looksLikeShort(playing, 334, 150_521)) // measured
        assertTrue(ShortsRule.looksLikeShort(playing, 334, 180_900))
        assertFalse(ShortsRule.looksLikeShort(playing, 334, 200_000))
    }

    @Test
    fun unknownLengthMeansStillLoadingNotAShort() {
        assertFalse(ShortsRule.looksLikeShort(playing, 6, 0)) // measured while a preview loads
        assertFalse(ShortsRule.looksLikeShort(playing, 334, 0))
        assertFalse(ShortsRule.looksLikeShort(playing, 334, -1))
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
