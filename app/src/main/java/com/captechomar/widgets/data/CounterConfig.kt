package com.captechomar.widgets.data

import android.text.format.DateUtils
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** How the time of a counter is written. Tapping the value on the widget goes to the next one. */
enum class CounterFormat(val id: String, val label: String) {
    DAYS("days", "Days only"),
    YMD("ymd", "Years, months, days"),
    TIMER("timer", "Timer (with seconds)");

    fun next(): CounterFormat = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromId(id: String?): CounterFormat = entries.firstOrNull { it.id == id } ?: DAYS
    }
}

/**
 * The time left of a timer counter: [days] whole days plus [remainderMs] of the current day. It counts down
 * ([countDown]) to the end of the day when there is a target and up from the start of the day when there is not.
 * [running] is false when there is nothing to tick (the target has passed, or the start is still to come).
 */
data class CounterTimer(val days: Long, val remainderMs: Long, val countDown: Boolean, val running: Boolean) {
    /** The clock part, written the way a Chronometer writes it (H:MM:SS, or MM:SS under an hour). */
    fun clock(): String = DateUtils.formatElapsedTime(remainderMs / 1000)

    fun text(): String = "${days}d ${clock()}"
}

/**
 * One counter and how its widget looks. Dates are saved as ISO text (yyyy-MM-dd); a blank date means "not picked
 * yet" and is read as today (start) or 30 days after the start (target) until the settings are saved.
 */
data class CounterConfig(
    val name: String = "My counter",
    val emoji: String = "⏳",
    val startDate: String = "",
    val targetDate: String = "",
    /** No target: count the days up from [startDate]. */
    val infinite: Boolean = false,
    val format: CounterFormat = CounterFormat.DAYS,
    val expressive: Boolean = true,
    val monoEmoji: Boolean = true,
    /** File name (in the app's files folder) of the background picture, or empty. */
    val bgFile: String = "",
) {
    val start: LocalDate get() = parse(startDate) ?: LocalDate.now()
    val target: LocalDate get() = parse(targetDate) ?: start.plusDays(DEFAULT_SPAN)

    /** Fills a blank start with today and a blank target with 30 days later, so the dates stop following the calendar. */
    fun stamped(): CounterConfig {
        val s = if (parse(startDate) == null) LocalDate.now().toString() else startDate
        val t = if (parse(targetDate) == null) LocalDate.parse(s).plusDays(DEFAULT_SPAN).toString() else targetDate
        return copy(startDate = s, targetDate = t)
    }

    /** Whole days from the start to [today]; none before the start. */
    fun passedDays(today: LocalDate = LocalDate.now()): Long = max(0L, ChronoUnit.DAYS.between(start, today))

    /** Whole days from the start to the target. */
    val totalDays: Long get() = max(0L, ChronoUnit.DAYS.between(start, target))

    /** Whole days from [today] to the target; none once it has come. */
    fun leftDays(today: LocalDate = LocalDate.now()): Long = max(0L, ChronoUnit.DAYS.between(today, target))

    fun reached(today: LocalDate = LocalDate.now()): Boolean = !infinite && !today.isBefore(target)

    /** How much of the way from the start to the target has been walked, 0..1 (always full without a target). */
    fun fraction(today: LocalDate = LocalDate.now()): Float = when {
        infinite -> 1f
        reached(today) -> 1f
        totalDays <= 0L -> 0f
        else -> (passedDays(today).toFloat() / totalDays).coerceIn(0f, 1f)
    }

    fun percent(today: LocalDate = LocalDate.now()): Int =
        if (infinite) 100 else (fraction(today) * 100f).roundToInt().coerceIn(0, 100)

    /** The small tag next to the date. */
    fun status(today: LocalDate = LocalDate.now()): String = when {
        today.isBefore(start) -> "Soon"
        infinite -> "Going"
        today.isAfter(target) -> "Done"
        today == target -> "Today"
        else -> "Going"
    }

    /** The big value for the days and years, months, days formats (the timer is drawn live, see [timer]). */
    fun valueText(today: LocalDate = LocalDate.now()): String {
        val from: LocalDate
        val to: LocalDate
        if (infinite) {
            from = start
            to = today
        } else {
            from = today
            to = target
        }
        if (!to.isAfter(from)) return plural(0, "day")
        return when (format) {
            CounterFormat.YMD -> {
                val p = Period.between(from, to)
                val parts = ArrayList<String>()
                if (p.years > 0) parts += plural(p.years.toLong(), "year")
                if (p.months > 0) parts += plural(p.months.toLong(), "month")
                if (p.days > 0) parts += plural(p.days.toLong(), "day")
                parts.joinToString(" ")
            }
            else -> plural(ChronoUnit.DAYS.between(from, to), "day")
        }
    }

    /** The state of the timer format at [nowMs]. */
    fun timer(nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): CounterTimer {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val today = now.toLocalDate()
        if (infinite) {
            if (start.isAfter(today)) return CounterTimer(0, 0, countDown = false, running = false)
            val sinceMidnight = Duration.between(today.atStartOfDay(zone), now).toMillis()
            return CounterTimer(ChronoUnit.DAYS.between(start, today), sinceMidnight, countDown = false, running = true)
        }
        if (!today.isBefore(target)) return CounterTimer(0, 0, countDown = true, running = false)
        val tomorrow = today.plusDays(1)
        val untilMidnight = Duration.between(now, tomorrow.atStartOfDay(zone)).toMillis()
        return CounterTimer(ChronoUnit.DAYS.between(tomorrow, target), untilMidnight, countDown = true, running = true)
    }

    fun toJson(): String = JSONObject()
        .put("name", name).put("emoji", emoji)
        .put("startDate", startDate).put("targetDate", targetDate)
        .put("infinite", infinite).put("format", format.id)
        .put("expressive", expressive).put("monoEmoji", monoEmoji)
        .put("bgFile", bgFile)
        .toString()

    companion object {
        const val DEFAULT_SPAN = 30L

        fun parse(text: String): LocalDate? = try {
            if (text.isBlank()) null else LocalDate.parse(text)
        } catch (_: Throwable) {
            null
        }

        /** "9 Jan 27" */
        fun shortDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM yy", Locale.getDefault()))

        /** "09 Jan 2027", for the date fields of the settings. */
        fun longDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))

        private fun plural(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"}"

        fun fromJson(json: String?): CounterConfig {
            val d = CounterConfig()
            if (json.isNullOrBlank()) return d
            return try {
                val o = JSONObject(json)
                CounterConfig(
                    name = o.optString("name", d.name),
                    emoji = o.optString("emoji", d.emoji),
                    startDate = o.optString("startDate", d.startDate),
                    targetDate = o.optString("targetDate", d.targetDate),
                    infinite = o.optBoolean("infinite", d.infinite),
                    format = CounterFormat.fromId(o.optString("format", d.format.id)),
                    expressive = o.optBoolean("expressive", d.expressive),
                    monoEmoji = o.optBoolean("monoEmoji", d.monoEmoji),
                    bgFile = o.optString("bgFile", d.bgFile),
                )
            } catch (_: Throwable) {
                d
            }
        }
    }
}
