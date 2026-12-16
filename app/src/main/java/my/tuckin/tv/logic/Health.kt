package my.tuckin.tv.logic

/** What the status screen says about whether Tuck-In TV can do its job right now. */
object Health {
    enum class Level { OK, PAUSED, ATTENTION }

    data class Problem(val label: String, val text: String)

    data class Summary(val level: Level, val text: String)

    /** Everything that stops the app from working, each with the button that fixes it. */
    fun problems(
        pinSet: Boolean,
        serviceOn: Boolean,
        shortsGateOn: Boolean,
        notificationAccess: Boolean,
    ): List<Problem> = buildList {
        if (!pinSet) add(Problem("PIN", "NOT SET. Nothing will lock until you set one"))
        if (!serviceOn) add(Problem("Service", "OFF. Press \"Open Accessibility settings\""))
        if (shortsGateOn && !notificationAccess) {
            add(Problem("Shorts gate", "ON, but notification access is missing. Press \"Open notification access\""))
        }
    }

    fun summary(problems: List<Problem>, nightLockOn: Boolean, shortsGateOn: Boolean): Summary = when {
        problems.isNotEmpty() -> Summary(Level.ATTENTION, "Needs attention")
        !nightLockOn && !shortsGateOn -> Summary(Level.PAUSED, "Both switches are off")
        else -> Summary(Level.OK, "All set. Tuck-In TV is watching.")
    }
}
