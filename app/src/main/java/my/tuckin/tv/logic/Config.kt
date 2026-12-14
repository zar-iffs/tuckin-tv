package my.tuckin.tv.logic

import java.time.LocalTime

/**
 * All schedule settings live here. Change a value, rebuild, reinstall.
 * (Times are read in the TV's own time zone, so check the TV clock first.)
 */
data class Config(
    /** The TV locks at this time every night. */
    val lockStart: LocalTime = LocalTime.of(23, 0),
    /** The night lock ends at this time; "Off for today" lasts until then. */
    val lockEnd: LocalTime = LocalTime.of(6, 0),
    /** On-screen reminders before the lock. */
    val reminders: List<LocalTime> = listOf(LocalTime.of(22, 0), LocalTime.of(22, 30)),
    /** "Remind me again in ..." choices on the night lock, in minutes. */
    val snoozeChoices: List<Long> = listOf(30, 60),
    /** After a correct PIN on the Shorts screen, the parent picks how long Shorts are allowed. */
    val shortsAllowChoices: List<Long> = listOf(30, 60),
    /** Apps whose media session is checked for Shorts. */
    val shortsPackages: Set<String> = setOf("com.google.android.youtube.tv"),
)
