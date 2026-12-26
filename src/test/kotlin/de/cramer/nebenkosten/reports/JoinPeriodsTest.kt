package de.cramer.nebenkosten.reports

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class JoinPeriodsTest {

    @Test
    fun `single period is returned unchanged`() {
        assertThat(joinPeriods(listOf("a"))).isEqualTo("a")
    }

    @Test
    fun `two periods are joined with und`() {
        assertThat(joinPeriods(listOf("a", "b"))).isEqualTo("a und b")
    }

    @Test
    fun `only the last of several periods is joined with und`() {
        assertThat(joinPeriods(listOf("a", "b", "c"))).isEqualTo("a, b und c")
    }

    @Test
    fun `empty list is rejected`() {
        assertThrows<IllegalStateException> { joinPeriods(emptyList()) }
    }
}
