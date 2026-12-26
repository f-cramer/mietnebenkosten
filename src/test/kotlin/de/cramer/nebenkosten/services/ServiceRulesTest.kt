package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.Contract
import de.cramer.nebenkosten.entities.Flat
import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.exceptions.ConflictException
import de.cramer.nebenkosten.forms.ContractForm
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import de.cramer.nebenkosten.testsupport.date
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.year2019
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
            .hasMessage("error.invoice.outsideOfContract")

        assertThat(invoiceService.getInvoices(includeClosed = true)).isEmpty()
    }

    @Test
    fun contractInvoiceSharingASingleDayWithTheContractIsAllowed() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1, "2019-01-01", "2019-06-30")

        val invoice = scenario.contractInvoice("Heizung", "100", contract, "2019-06-30", "2019-12-31")

        assertThat(invoiceService.getInvoice(invoice.id).id).isEqualTo(invoice.id)
    }

    @Test
    fun movingAContractAwayFromItsInvoiceIsRejected() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        scenario.contractInvoice("Heizung", "100", contract, "2019-07-01", "2019-12-31")

        assertThatThrownBy { edit(contract, end = "2019-06-30") }
            .isInstanceOf(ConflictException::class.java)
            .hasMessage("error.contract.invoiceOutsideOfContract")

        assertThat(contractService.getContract(contract.id).period).isEqualTo(year2019())
    }

    @Test
    fun movingAContractIsAllowedIfItSharesASingleDayWithItsInvoice() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        scenario.contractInvoice("Heizung", "100", contract, "2019-07-01", "2019-12-31")

        edit(contract, end = "2019-07-01")

        assertThat(contractService.getContract(contract.id).period).isEqualTo(period("2019-01-01", "2019-07-01"))
    }

    @Test
    fun invoicesOfOtherContractsAndGeneralInvoicesDoNotPreventMovingAContract() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        val other = scenario.contract(scenario.flat("B", 50), scenario.tenant("Anderer"), 1)
        scenario.contractInvoice("Heizung", "100", other, "2019-07-01", "2019-12-31")
        scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea, "2019-07-01", "2019-12-31")

        edit(contract, end = "2019-06-30")

        assertThat(contractService.getContract(contract.id).period).isEqualTo(period("2019-01-01", "2019-06-30"))
    }

    @Test
    fun extendingAContractIntoItsFollowUpContractIsRejected() {
        val a = scenario.flat("A", 50)
        val contract = scenario.contract(a, scenario.tenant("Erster"), 1)
        scenario.contract(a, scenario.tenant("Zweiter"), 1, "2020-01-01", null)

        assertThatThrownBy { edit(contract, end = "2020-01-01") }
            .isInstanceOf(ConflictException::class.java)
            .hasMessage("error.contract.flatAlreadyInUse")

        assertThat(contractService.getContract(contract.id).period).isEqualTo(year2019())
    }

    @Test
    fun movingAContractToAnOccupiedFlatIsRejected() {
        val a = scenario.flat("A", 50)
        val b = scenario.flat("B", 50)
        val contract = scenario.contract(a, scenario.tenant("Erster"), 1)
        scenario.contract(b, scenario.tenant("Zweiter"), 1)

        assertThatThrownBy { edit(contract, flat = b) }
            .isInstanceOf(ConflictException::class.java)
            .hasMessage("error.contract.flatAlreadyInUse")

        assertThat(contractService.getContract(contract.id).flat).isEqualTo(a)
    }

    @Test
    fun editingAContractWithoutCollisionIsAllowed() {
        val a = scenario.flat("A", 50)
        val contract = scenario.contract(a, scenario.tenant("Erster"), 1)
        scenario.contract(a, scenario.tenant("Zweiter"), 1, "2020-01-01", null)

        edit(contract, persons = 3)

        assertThat(contractService.getContract(contract.id).persons).isEqualTo(3)
    }

    private fun edit(contract: Contract, flat: Flat = contract.flat, persons: Int = contract.persons, end: String = "2019-12-31"): Contract =
        contractService.editContract(contract.id, ContractForm(flat.id, contract.tenant.id, persons, contract.period.start, date(end)))
}
