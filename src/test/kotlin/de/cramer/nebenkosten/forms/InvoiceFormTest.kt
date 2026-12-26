package de.cramer.nebenkosten.forms

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.testsupport.date
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class InvoiceFormTest {

    @Test
    fun `missing end is rejected`() {
        assertThrows<BadRequestException> { form("2019-01-01", null).validate() }
    }

    @Test
    fun `start after end is rejected`() {
        assertThrows<BadRequestException> { form("2019-01-02", "2019-01-01").validate() }
    }

    @Test
    fun `start equal to end is accepted`() {
        assertDoesNotThrow { form("2019-01-01", "2019-01-01").validate() }
    }

    private fun form(start: String, end: String?) =
        InvoiceForm("Wasser", 1000, InvoiceType.General, SplitAlgorithmType.ByArea, null, 0, date(start), end?.let(::date))
}
