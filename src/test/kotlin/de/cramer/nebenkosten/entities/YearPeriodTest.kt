package de.cramer.nebenkosten.entities

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.context.support.ResourceBundleMessageSource
import java.time.Year
import java.util.Locale

class YearPeriodTest {

    private fun years(start: Int, end: Int?): YearPeriod = YearPeriod(Year.of(start), end?.let { Year.of(it) })

    @Test
    fun `identical single-year periods overlap`() {
        assertThat(years(2019, 2019).isOverlapping(years(2019, 2019))).isTrue()
    }

    @Test
    fun `closed period overlaps open period starting in its last year`() {
        assertThat(years(2014, 2016).isOverlapping(years(2016, null))).isTrue()
    }

    @Test
    fun `closed period does not overlap open period starting after its end`() {
        assertThat(years(2014, 2016).isOverlapping(years(2017, null))).isFalse()
    }

    @Test
    fun `open period overlaps single-year period after its start`() {
        assertThat(years(2017, null).isOverlapping(years(2019, 2019))).isTrue()
    }

    @Test
    fun `intersect of periods touching in one year is that year`() {
        assertThat(years(2014, 2016).intersect(years(2016, 2020))).isEqualTo(years(2016, 2016))
    }

    @Test
    fun `start after end is rejected`() {
        assertThatThrownBy { years(2020, 2019) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `closed period is formatted with both years`() {
        assertThat(format(years(2015, 2018))).isEqualTo("2015 bis 2018")
    }

    @Test
    fun `open period is formatted with its first year`() {
        assertThat(format(years(2023, null))).isEqualTo("seit 2023")
    }

    @Test
    fun `single-year period is formatted as that year`() {
        assertThat(format(years(2019, 2019))).isEqualTo("2019")
    }

    private fun format(period: YearPeriod): String =
        period.format(ResourceBundleMessageSource().apply { setBasename("messages") }, Locale.GERMAN)
}
