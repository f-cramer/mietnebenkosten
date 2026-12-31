package de.cramer.nebenkosten.entities

import jakarta.persistence.Basic
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import org.springframework.context.MessageSource
import java.time.Year
import java.util.Locale

@Embeddable
data class YearPeriod(
    @Column(name = "start")
    val start: Year,

    @Basic(optional = true)
    @Column(name = "end", nullable = true)
    val end: Year? = null,
) : Comparable<YearPeriod> {
    init {
        require(end == null || !start.isAfter(end)) { "start cannot be after end ($start > $end)" }
    }

    fun isOverlapping(other: YearPeriod): Boolean {
        val end = end
        val oEnd = other.end
        if (end == null && oEnd == null) {
            return true
        }

        val start = start
        val oStart = other.start

        return when {
            end == null -> oEnd!! >= start
            oEnd == null -> end >= oStart
            oStart <= start -> start <= oEnd
            start <= oStart -> oStart <= end
            oStart < end -> end <= oEnd
            start < oEnd -> oEnd <= end
            else -> false
        }
    }

    fun intersect(other: YearPeriod): YearPeriod {
        require(isOverlapping(other)) { "$this is not overlapping $other" }

        val start = maxOf(start, other.start)
        val thisEnd = end
        val otherEnd = other.end
        val end = if (thisEnd != null && otherEnd != null) {
            minOf(thisEnd, otherEnd)
        } else {
            thisEnd ?: otherEnd
        }
        return YearPeriod(start, end)
    }

    override fun compareTo(other: YearPeriod): Int = COMPARATOR.compare(this, other)

    override fun toString(): String = if (end == null) {
        "$start - open"
    } else {
        "$start - $end"
    }

    // the years are passed as strings, numbers would get a thousands separator
    fun format(messageSource: MessageSource, locale: Locale): String = when (end) {
        null -> messageSource.getMessage("LocalDatePeriod.open", arrayOf(start.toString()), locale)
        start -> start.toString()
        else -> messageSource.getMessage("LocalDatePeriod.closed", arrayOf(start.toString(), end.toString()), locale)
    }

    companion object {

        private val COMPARATOR = compareBy<YearPeriod> { it.start }.thenBy(nullsLast()) { it.end }
    }
}
