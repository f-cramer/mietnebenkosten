package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.ByAreaSplitAlgorithm
import de.cramer.nebenkosten.entities.ContractInvoice
import de.cramer.nebenkosten.entities.GeneralInvoice
import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.exceptions.NotFoundException
import de.cramer.nebenkosten.forms.InvoiceForm
import de.cramer.nebenkosten.forms.InvoiceType
import de.cramer.nebenkosten.repositories.ContractRepository
import de.cramer.nebenkosten.repositories.FlatRepository
import de.cramer.nebenkosten.repositories.InvoiceRepository
import de.cramer.nebenkosten.repositories.TenantRepository
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import de.cramer.nebenkosten.testsupport.date
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

// Runs without a test transaction: the bug only shows when delete and save commit separately.
// Nothing is rolled back, so the cleanup in tearDown is essential for the other test classes.
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InvoiceTypeChangeTest @Autowired constructor(
    private val flatService: FlatService,
    private val tenantService: TenantService,
    private val contractService: ContractService,
    private val invoiceService: InvoiceService,
    private val landlordService: LandlordService,
    private val invoiceRepository: InvoiceRepository,
    private val contractRepository: ContractRepository,
    private val flatRepository: FlatRepository,
    private val tenantRepository: TenantRepository,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @AfterEach
    fun tearDown() {
        invoiceRepository.deleteAll()
        contractRepository.deleteAll()
        flatRepository.deleteAll()
        tenantRepository.deleteAll()
    }

    @Test
    fun generalInvoiceBecomesContractInvoiceWithNewId() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        val old = scenario.generalInvoice("Wasser", "100.00", SplitAlgorithmType.ByArea)

        val result = invoiceService.editInvoice(old.id, form("Wasser", InvoiceType.Contract, contract = contract.id))

        assertThat(result).isInstanceOf(ContractInvoice::class.java)
        assertThat(result.id).isNotEqualTo(old.id)
        assertThat(invoiceService.getInvoices(includeClosed = true).map { it.id }).containsExactly(result.id)
        assertThatThrownBy { invoiceService.getInvoice(old.id) }.isInstanceOf(NotFoundException::class.java)
    }

    @Test
    fun contractInvoiceBecomesGeneralInvoiceWithNewId() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        val old = scenario.contractInvoice("Wasser", "100.00", contract)

        val result = invoiceService.editInvoice(old.id, form("Wasser", InvoiceType.General, split = SplitAlgorithmType.ByArea))

        assertThat(result).isInstanceOf(GeneralInvoice::class.java)
        assertThat((result as GeneralInvoice).splitAlgorithm).isEqualTo(ByAreaSplitAlgorithm)
        assertThat(result.id).isNotEqualTo(old.id)
        assertThat(invoiceService.getInvoices(includeClosed = true).map { it.id }).containsExactly(result.id)
        assertThatThrownBy { invoiceService.getInvoice(old.id) }.isInstanceOf(NotFoundException::class.java)
    }

    @Test
    fun editWithoutTypeChangeKeepsId() {
        val old = scenario.generalInvoice("Wasser", "100.00", SplitAlgorithmType.ByArea)

        val result = invoiceService.editInvoice(old.id, form("Strom", InvoiceType.General, split = SplitAlgorithmType.ByArea))

        assertThat(result.id).isEqualTo(old.id)
        assertThat(invoiceService.getInvoice(old.id).description).isEqualTo("Strom")
    }

    @Test
    fun typeChangeToUnknownContractKeepsOldInvoice() {
        val old = scenario.generalInvoice("Wasser", "100.00", SplitAlgorithmType.ByArea)

        assertThatThrownBy { invoiceService.editInvoice(old.id, form("Wasser", InvoiceType.Contract, contract = 999999)) }
            .isInstanceOf(NotFoundException::class.java)

        val unchanged = invoiceService.getInvoice(old.id)
        assertThat(unchanged).isInstanceOf(GeneralInvoice::class.java)
        assertThat(unchanged.description).isEqualTo("Wasser")
    }

    @Test
    fun typeChangeToContractOutsideOfInvoicePeriodKeepsOldInvoice() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1, "2018-01-01", "2018-12-31")
        val old = scenario.generalInvoice("Wasser", "100.00", SplitAlgorithmType.ByArea)

        assertThatThrownBy { invoiceService.editInvoice(old.id, form("Strom", InvoiceType.Contract, contract = contract.id)) }
            .isInstanceOf(BadRequestException::class.java)

        val unchanged = invoiceService.getInvoice(old.id)
        assertThat(unchanged).isInstanceOf(GeneralInvoice::class.java)
        assertThat(unchanged.description).isEqualTo("Wasser")
    }

    @Test
    fun editToPeriodOutsideOfContractKeepsOldInvoice() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        val old = scenario.contractInvoice("Heizung", "100.00", contract)

        assertThatThrownBy { invoiceService.editInvoice(old.id, form("Strom", InvoiceType.Contract, contract = contract.id, start = "2020-01-01", end = "2020-12-31")) }
            .isInstanceOf(BadRequestException::class.java)

        val unchanged = invoiceService.getInvoice(old.id)
        assertThat(unchanged.description).isEqualTo("Heizung")
        assertThat(unchanged.period).isEqualTo(year2019())
    }

    @Test
    fun editToPeriodSharingASingleDayWithTheContractIsAllowed() {
        val contract = scenario.contract(scenario.flat("A", 50), scenario.tenant("Mieter"), 1)
        val old = scenario.contractInvoice("Heizung", "100.00", contract)

        val result = invoiceService.editInvoice(old.id, form("Heizung", InvoiceType.Contract, contract = contract.id, start = "2019-12-31", end = "2020-12-31"))

        assertThat(result.id).isEqualTo(old.id)
        assertThat(invoiceService.getInvoice(old.id).period).isEqualTo(period("2019-12-31", "2020-12-31"))
    }

    private fun form(description: String, type: InvoiceType, split: SplitAlgorithmType? = null, contract: Long? = null, start: String = "2019-01-01", end: String = "2019-12-31") =
        InvoiceForm(description, 10000, type, split, contract, 0, date(start), date(end))
}
