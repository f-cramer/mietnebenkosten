package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.exceptions.ConflictException
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class ServiceRulesTest @Autowired constructor(
    private val flatService: FlatService,
    private val tenantService: TenantService,
    private val contractService: ContractService,
    private val invoiceService: InvoiceService,
    private val landlordService: LandlordService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @Test
    fun overlappingContractOnSameFlatIsRejected() {
        val a = scenario.flat("A", 50)
        scenario.contract(a, scenario.tenant("Erster"), 1)

        assertThatThrownBy { scenario.contract(a, scenario.tenant("Zweiter"), 1, "2019-06-01", "2020-06-30") }
            .isInstanceOf(ConflictException::class.java)
    }

    @Test
    fun followUpContractOnSameFlatIsAllowed() {
        val a = scenario.flat("A", 50)
        scenario.contract(a, scenario.tenant("Erster"), 1)

        val followUp = scenario.contract(a, scenario.tenant("Zweiter"), 1, "2020-01-01", null)

        assertThat(contractService.getContract(followUp.id).id).isEqualTo(followUp.id)
    }

    @Test
    fun contractInvoiceOutsideOfContractPeriodIsRejected() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1, "2019-01-01", "2019-06-30")

        assertThatThrownBy { scenario.contractInvoice("Heizung", "100", contract, "2019-07-01", "2019-12-31") }
            .isInstanceOf(BadRequestException::class.java)
            .message().isNotBlank()

        assertThat(invoiceService.getInvoices(includeClosed = true)).isEmpty()
    }

    @Test
    fun contractInvoiceSharingASingleDayWithTheContractIsAllowed() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1, "2019-01-01", "2019-06-30")

        val invoice = scenario.contractInvoice("Heizung", "100", contract, "2019-06-30", "2019-12-31")

        assertThat(invoiceService.getInvoice(invoice.id).id).isEqualTo(invoice.id)
    }
}
