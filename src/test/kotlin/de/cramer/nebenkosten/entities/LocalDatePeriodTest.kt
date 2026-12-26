package de.cramer.nebenkosten.entities

import de.cramer.nebenkosten.testsupport.date
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Year
import java.time.YearMonth

class LocalDatePeriodTest {

    @Test
    fun `periods sharing a single day overlap`() {
        assertThat(period("2019-01-01", "2019-06-30").isOverlapping(period("2019-06-30", "2019-12-31"))).isTrue()
    }

    @Test
    fun `adjacent periods do not overlap`() {
        assertThat(period("2019-01-01", "2019-06-30").isOverlapping(period("2019-07-01", "2019-12-31"))).isFalse()
    }

    @Test
    fun `contained period overlaps in both directions`() {
        val inner = period("2019-03-01", "2019-03-31")

        assertThat(inner.isOverlapping(year2019())).isTrue()
        assertThat(year2019().isOverlapping(inner)).isTrue()
    }

    @Test
    fun `two open periods overlap`() {
        assertThat(period("2019-01-01", null).isOverlapping(period("2020-01-01", null))).isTrue()
    }

    @Test
    fun `open period does not overlap closed period ending before its start`() {
        assertThat(period("2019-01-01", null).isOverlapping(period("2018-01-01", "2018-12-31"))).isFalse()
    }

    @Test
    fun `open period overlaps closed period ending on its start`() {
        assertThat(period("2019-01-01", null).isOverlapping(period("2018-01-01", "2019-01-01"))).isTrue()
    }

    @Test
    fun `intersect with period overlapping the start`() {
        assertThat(year2019().intersect(period("2018-07-01", "2019-06-30"))).isEqualTo(period("2019-01-01", "2019-06-30"))
    }

    @Test
    fun `intersect with open period`() {
        assertThat(year2019().intersect(period("2019-07-01", null))).isEqualTo(period("2019-07-01", "2019-12-31"))
    }

    @Test
    fun `intersect with disjoint period fails`() {
        assertThatThrownBy { year2019().intersect(period("2020-01-01", "2020-12-31")) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `start after end is rejected`() {
        assertThatThrownBy { LocalDatePeriod(date("2019-02-01"), date("2019-01-31")) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `sorts by start and then open end last`() {
        val open = period("2019-01-01", null)
        val firstHalf = period("2019-01-01", "2019-06-30")
        val previousYear = period("2018-01-01", "2018-12-31")

        assertThat(listOf(open, firstHalf, previousYear).sorted()).containsExactly(previousYear, firstHalf, open)
    }

    @Test
    fun `ofYear covers the whole year`() {
        assertThat(LocalDatePeriod.ofYear(Year.of(2020))).isEqualTo(period("2020-01-01", "2020-12-31"))
    }

    @Test
    fun `ofMonth covers the whole month including leap day`() {
        assertThat(LocalDatePeriod.ofMonth(YearMonth.of(2020, 2))).isEqualTo(period("2020-02-01", "2020-02-29"))
    }
}
