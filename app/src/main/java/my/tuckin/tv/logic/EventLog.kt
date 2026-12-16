package my.tuckin.tv.logic

import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The short "Recent" list on the setup screen: the last few things that happened, in words a parent
 * can read ("Reminder shown", "Shorts allowed for 30 minutes"). Newest first, kept tiny on purpose.
 */
object EventLog {
    const val MAX = 5

    data class Entry(val epochSecond: Long, val text: String)

    fun parse(raw: String?): List<Entry> =
        raw.orEmpty().lineSequence().mapNotNull { line ->
            val bar = line.indexOf('|')
            val sec = if (bar > 0) line.substring(0, bar).toLongOrNull() else null
            if (sec == null) null else Entry(sec, line.substring(bar + 1))
        }.toList()

    fun encode(entries: List<Entry>): String = entries.joinToString("\n") { "${it.epochSecond}|${it.text}" }

    /** Adds an entry at the front. The same text twice in a row only refreshes the time, so a retry does not push real events out. */
    fun add(existing: List<Entry>, epochSecond: Long, text: String, max: Int = MAX): List<Entry> {
        val clean = text.replace('\n', ' ').replace('|', ' ').trim().take(80)
        if (clean.isEmpty()) return existing
        val head = existing.firstOrNull()
        val rest = if (head != null && head.text == clean) existing.drop(1) else existing
        return (listOf(Entry(epochSecond, clean)) + rest).take(max)
    }

    /** "22:30" for today, "Yesterday 22:30", or "14 Dec 22:30". */
    fun whenLabel(entry: Entry, now: ZonedDateTime): String {
        val at = Instant.ofEpochSecond(entry.epochSecond).atZone(now.zone)
        val time = at.format(DateTimeFormatter.ofPattern("HH:mm"))
        return when (at.toLocalDate()) {
            now.toLocalDate() -> time
            now.toLocalDate().minusDays(1) -> "Yesterday $time"
            else -> at.format(DateTimeFormatter.ofPattern("d MMM")) + " " + time
        }
    }

    /** Problems are logged as "Problem: ..." so the screen can colour them. */
    fun isProblem(entry: Entry): Boolean = entry.text.startsWith(PROBLEM_PREFIX)

    const val PROBLEM_PREFIX = "Problem: "
}
