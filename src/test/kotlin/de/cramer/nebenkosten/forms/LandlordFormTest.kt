package de.cramer.nebenkosten.forms

import de.cramer.nebenkosten.exceptions.BadRequestException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import java.time.Year

class LandlordFormTest {

    @Test
    fun `start after end is rejected`() {
        val exception = assertThrows<BadRequestException> { form(Year.of(2020), Year.of(2019)).validate() }

        assertThat(exception).hasMessage("error.period.startAfterEnd")
    }

    @Test
    fun `start equal to end is accepted`() {
        assertDoesNotThrow { form(Year.of(2019), Year.of(2019)).validate() }
    }

    @Test
    fun `open end is accepted`() {
        assertDoesNotThrow { form(Year.of(2019), null).validate() }
    }

    private fun form(start: Year, end: Year?) = LandlordForm("Erika", "Muster", "Hauptstrasse", 1, "12345", "Musterstadt", null, "DE02120300000000202051", start, end)
}
