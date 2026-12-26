package de.cramer.nebenkosten.extensions

import de.cramer.nebenkosten.testsupport.fixedClock
import de.cramer.nebenkosten.testsupport.period
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class LocalDatePeriodExtensionsTest {

    @Test
    fun `full months count one each`() {
        assertLength("2019-01-01", "2019-12-31", 12.0)
        assertLength("2019-01-01", "2019-06-30", 6.0)
    }

    @Test
    fun `full february counts one in common and leap years`() {
        assertLength("2019-02-01", "2019-02-28", 1.0)
        assertLength("2020-02-01", "2020-02-29", 1.0)
    }

    @Test
    fun `partial months count days divided by length of that month`() {
        assertLength("2019-01-15", "2019-03-31", 2 + 17.0 / 31)
        assertLength("2019-01-15", "2019-01-31", 17.0 / 31)
        assertLength("2019-03-10", "2019-03-20", 11.0 / 31)
        assertLength("2019-03-10", "2019-03-10", 1.0 / 31)
        assertLength("2019-07-17", "2019-08-16", 15.0 / 31 + 16.0 / 31)
    }

    @Test
    fun `split of a year at the 16th of july sums to twelve and a half`() {
        assertLength("2019-01-01", "2019-07-16", 6 + 16.0 / 31)
        assertLength("2019-07-17", "2019-12-31", 5 + 15.0 / 31)
    }

    @Test
    fun `open end uses the given clock`() {
        assertThat(period("2019-01-01", null).getLengthInMonths(fixedClock("2020-12-31")))
            .isCloseTo(24.0, within(1e-9))
    }

    private fun assertLength(start: String, end: String, expected: Double) {
        assertThat(period(start, end).getLengthInMonths()).isCloseTo(expected, within(1e-9))
    }
}
