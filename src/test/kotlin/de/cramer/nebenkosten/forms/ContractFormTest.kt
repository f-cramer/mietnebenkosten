package de.cramer.nebenkosten.forms

import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.testsupport.date
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class ContractFormTest {

    @Test
    fun `start after end is rejected`() {
        val exception = assertThrows<BadRequestException> { form("2019-01-02", "2019-01-01").validate() }

        assertThat(exception).hasMessage("error.period.startAfterEnd")
    }

    @Test
    fun `open end is accepted`() {
        assertDoesNotThrow { form("2019-01-01", null).validate() }
    }

    private fun form(start: String, end: String?) = ContractForm(1, 1, 1, date(start), end?.let(::date))
}
