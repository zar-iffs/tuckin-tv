package my.tuckin.tv.logic

import java.time.LocalTime

/**
 * The schedule. The bedtime is chosen on the settings screen (see [forBedtime]); the wake-up time,
 * snooze and allowance choices are set here. Change a value, rebuild, reinstall.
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
) {
    companion object {
        val DEFAULT_BEDTIME: LocalTime = LocalTime.of(23, 0)

        /** Bedtimes a parent can pick on the settings screen. All in the evening, so reminders never wrap past midnight. */
        val bedtimeChoices: List<LocalTime> = listOf(
            LocalTime.of(21, 0), LocalTime.of(21, 30), LocalTime.of(22, 0),
            LocalTime.of(22, 30), LocalTime.of(23, 0), LocalTime.of(23, 30),
        )

        /** Lock at [bedtime]; reminders 60 and 30 minutes before it. The wake-up time stays 06:00. */
        fun forBedtime(bedtime: LocalTime): Config = Config(
            lockStart = bedtime,
            reminders = listOf(bedtime.minusMinutes(60), bedtime.minusMinutes(30)),
        )
    }
}
