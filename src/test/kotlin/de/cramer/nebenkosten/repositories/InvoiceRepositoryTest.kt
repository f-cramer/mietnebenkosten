package de.cramer.nebenkosten.repositories

import de.cramer.nebenkosten.entities.ByAreaSplitAlgorithm
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.generalInvoice
import de.cramer.nebenkosten.testsupport.period
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException

@IntegrationTest
class InvoiceRepositoryTest @Autowired constructor(
    private val invoiceRepository: InvoiceRepository,
) {

    @Test
    fun invoiceWithoutEndIsRejectedByTheDatabase() {
        val invoice = generalInvoice("100", ByAreaSplitAlgorithm, period("2019-01-01", null))

        assertThatThrownBy { invoiceRepository.saveAndFlush(invoice) }
            .isInstanceOf(DataIntegrityViolationException::class.java)
            .hasMessageContaining("\"end\"")
    }
}
