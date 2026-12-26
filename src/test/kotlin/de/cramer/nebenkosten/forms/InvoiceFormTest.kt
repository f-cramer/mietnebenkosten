package de.cramer.nebenkosten.forms

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.testsupport.date
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class InvoiceFormTest {

    @Test
    fun `missing end is rejected`() {
        assertRejected(form(end = null), "error.invoice.missingEnd")
    }

    @Test
    fun `start after end is rejected`() {
        assertRejected(form(start = "2019-01-02", end = "2019-01-01"), "error.period.startAfterEnd")
    }

    @Test
    fun `start equal to end is accepted`() {
        assertDoesNotThrow { form(start = "2019-01-01", end = "2019-01-01").validate() }
    }

    @Test
    fun `general invoice without split algorithm is rejected`() {
        assertRejected(form(split = null), "error.invoice.missingSplitAlgorithm")
    }

    @Test
    fun `contract invoice without contract is rejected`() {
        assertRejected(form(type = InvoiceType.Contract), "error.invoice.missingContract")
    }

    private fun assertRejected(form: InvoiceForm, message: String) {
        assertThat(assertThrows<BadRequestException> { form.validate() }).hasMessage(message)
    }

    private fun form(start: String = "2019-01-01", end: String? = "2019-12-31", type: InvoiceType = InvoiceType.General, split: SplitAlgorithmType? = SplitAlgorithmType.ByArea) =
        InvoiceForm("Wasser", 1000, type, split, null, 0, date(start), end?.let(::date))
}
