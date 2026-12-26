package de.cramer.nebenkosten.extensions

import de.cramer.nebenkosten.entities.LocalDatePeriod
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Every full calendar month counts 1, a partial month counts the days of the period within that month
 * divided by the length of that month. An open end is replaced by today according to [clock].
 */
fun LocalDatePeriod.getLengthInMonths(clock: Clock = Clock.systemDefaultZone()): Double {
    val end = this.end ?: LocalDate.now(clock)

    val firstMonth = YearMonth.from(start)
    val lastMonth = YearMonth.from(end)
    val monthCount = firstMonth.until(lastMonth, ChronoUnit.MONTHS)

    return (0..monthCount).sumOf { offset ->
        val month = firstMonth.plusMonths(offset)
        val from = maxOf(start, month.atDay(1))
        val to = minOf(end, month.atEndOfMonth())
        (from.until(to, ChronoUnit.DAYS) + 1).toDouble() / month.lengthOfMonth()
    }
}

/**
 * Sorts the periods and merges those that overlap or directly follow each other. An open end swallows
 * everything after it and is contained exactly once.
 */
fun Sequence<LocalDatePeriod>.merge(): List<LocalDatePeriod> {
    val result = mutableListOf<LocalDatePeriod>()

    var start: LocalDate? = null
    var end: LocalDate? = null
    for (period in sorted()) {
        if (start == null) {
            start = period.start
            end = period.end
        } else if (end != null && period.start <= end.plusDays(1)) {
            val periodEnd = period.end
            end = if (periodEnd == null) null else maxOf(end, periodEnd)
        } else {
            result += LocalDatePeriod(start, end)
            start = period.start
            end = period.end
        }

        if (end == null) {
            break
        }
    }

    if (start != null) {
        result += LocalDatePeriod(start, end)
    }

    return result
}
