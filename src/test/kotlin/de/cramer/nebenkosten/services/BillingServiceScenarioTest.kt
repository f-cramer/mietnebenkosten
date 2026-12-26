package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.Billing
import de.cramer.nebenkosten.entities.Flat
import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.entities.Tenant
import de.cramer.nebenkosten.exceptions.NoLandlordFoundException
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import de.cramer.nebenkosten.testsupport.assertMoney
import de.cramer.nebenkosten.testsupport.entry
import de.cramer.nebenkosten.testsupport.of
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.vacancy
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.Year
import java.util.Locale

@IntegrationTest
class BillingServiceScenarioTest @Autowired constructor(
    private val flatService: FlatService,
    private val tenantService: TenantService,
    private val contractService: ContractService,
    private val invoiceService: InvoiceService,
    private val landlordService: LandlordService,
    private val billingService: BillingService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    private class House(val a: Flat, val b: Flat, val m1: Tenant, val m2: Tenant)

    /** A = 60 m2 with M1 (2 persons), B = 40 m2 with M2 (1 person), both for the whole year, plus (optionally) the three standard invoices. */
    private fun s1House(withInvoices: Boolean = true): House {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 2)
        scenario.contract(b, m2, 1)
        if (withInvoices) {
            standardInvoices()
        }
        return House(a, b, m1, m2)
    }

    private fun standardInvoices() {
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)
        scenario.generalInvoice("Linear", "100", SplitAlgorithmType.Linear)
    }

    private fun billings(year: Int = 2019) = billingService.createBillings(Year.of(year), Locale.GERMAN)

    private fun Billing.descriptions() = entries.map { it.invoice.description }

    private fun assertValue(actual: BigDecimal?, expected: String) {
        assertThat(actual).isCloseTo(BigDecimal(expected), within(BigDecimal("0.000001")))
    }

    @Test
    fun s1TwoTenantsWholeYear() {
        val house = s1House()

        val billings = billings()

        assertThat(billings).hasSize(2)
        val m1 = billings.of(house.m1)
        val m2 = billings.of(house.m2)
        assertThat(m1.periods).containsExactly(year2019())
        assertThat(m2.periods).containsExactly(year2019())
        // Fläche: 1000 * 60/100 = 600, 1000 * 40/100 = 400
        assertMoney(m1.entry("Fläche").proportionalPrice, "600")
        assertMoney(m2.entry("Fläche").proportionalPrice, "400")
        // Personen: person months M1 2 * 12 = 24, M2 1 * 12 = 12, sum 36 -> 300 * 24/36 = 200, 300 * 12/36 = 100
        assertMoney(m1.entry("Personen").proportionalPrice, "200")
        assertMoney(m2.entry("Personen").proportionalPrice, "100")
        // Linear: 100 / 2 flats
        assertMoney(m1.entry("Linear").proportionalPrice, "50")
        assertMoney(m2.entry("Linear").proportionalPrice, "50")
        assertMoney(m1.total, "850")
        assertMoney(m2.total, "550")
        // total / proportional values: area 60 + 40 = 100, person months 24 + 12 = 36, linear 1 + 1 = 2
        assertValue(m1.entry("Fläche").totalValue, "100")
        assertValue(m1.entry("Fläche").proportionalValue, "60")
        assertValue(m2.entry("Fläche").proportionalValue, "40")
        assertValue(m1.entry("Personen").totalValue, "36")
        assertValue(m1.entry("Personen").proportionalValue, "24")
        assertValue(m2.entry("Personen").proportionalValue, "12")
        assertValue(m1.entry("Linear").totalValue, "2")
        assertValue(m1.entry("Linear").proportionalValue, "1")
        assertValue(m2.entry("Linear").proportionalValue, "1")
    }

    @Test
    fun s2TenantChangeInFlatB() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        val m3 = scenario.tenant("M3")
        scenario.contract(a, m1, 2)
        scenario.contract(b, m2, 1, end = "2019-06-30")
        scenario.contract(b, m3, 1, start = "2019-07-01")
        standardInvoices()

        val billings = billings()

        assertThat(billings).hasSize(3)
        // M1 unchanged
        assertMoney(billings.of(m1).entry("Fläche").proportionalPrice, "600")
        assertMoney(billings.of(m1).entry("Personen").proportionalPrice, "200")
        assertMoney(billings.of(m1).entry("Linear").proportionalPrice, "50")
        // M2 and M3 each half a year of B: 400 / 2, 300 * 6/36 = 50 (person months 24 + 6 + 6 = 36), 50 / 2
        for (tenant in listOf(m2, m3)) {
            assertMoney(billings.of(tenant).entry("Fläche").proportionalPrice, "200")
            assertMoney(billings.of(tenant).entry("Personen").proportionalPrice, "50")
            assertMoney(billings.of(tenant).entry("Linear").proportionalPrice, "25")
        }
    }

    @Test
    fun s3FlatBVacantFromJuly() {
        val house = scenario.run {
            landlord()
            val a = flat("A", 60)
            val b = flat("B", 40)
            val m1 = tenant("M1")
            val m2 = tenant("M2")
            contract(a, m1, 2)
            contract(b, m2, 1, end = "2019-06-30")
            House(a, b, m1, m2)
        }
        standardInvoices()

        val billings = billings()

        val vacancy = billings.vacancy(house.b)
        // Fläche: 1000 * 40/100 * 6/12 = 200, linear: 100 * 1/2 * 6/12 = 25
        assertMoney(vacancy.entry("Fläche").proportionalPrice, "200")
        assertMoney(vacancy.entry("Linear").proportionalPrice, "25")
        // vacancy has 0 person months, so no entry at all
        assertThat(vacancy.entries.map { it.invoice.description }).doesNotContain("Personen")
        // Personen: person months M1 24, M2 6, vacancy 0 -> 300 * 6/30 = 60, 300 * 24/30 = 240
        val m2 = billings.of(house.m2)
        assertMoney(m2.entry("Fläche").proportionalPrice, "200")
        assertMoney(m2.entry("Personen").proportionalPrice, "60")
        assertMoney(m2.entry("Linear").proportionalPrice, "25")
        val m1 = billings.of(house.m1)
        assertMoney(m1.entry("Fläche").proportionalPrice, "600")
        assertMoney(m1.entry("Personen").proportionalPrice, "240")
        assertMoney(m1.entry("Linear").proportionalPrice, "50")
    }

    @Test
    fun s4ContractInvoiceGoesOnlyToItsTenant() {
        val house = s1House()
        val contract = contractService.getContractsByFlatAndPeriod(house.a, year2019()).single()
        scenario.contractInvoice("Heizung", "-415.66", contract)

        val billings = billings()

        assertMoney(billings.of(house.m1).entry("Heizung").proportionalPrice, "-415.66")
        assertThat(billings.of(house.m2).entries.map { it.invoice.description }).doesNotContain("Heizung")
    }

    @Test
    fun s5TenantWithGapBetweenContracts() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 1, end = "2019-03-31")
        scenario.contract(a, m1, 1, start = "2019-07-01")
        scenario.contract(b, m2, 1)
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)

        val billings = billings()

        // M1: 1000 * 60/100 * (3 + 6)/12 = 450, vacancy A (Apr-Jun): 600 * 3/12 = 150, M2: 400
        val m1Billing = billings.of(m1)
        assertThat(m1Billing.periods).containsExactly(period("2019-01-01", "2019-03-31"), period("2019-07-01", "2019-12-31"))
        assertMoney(m1Billing.total, "450")
        val vacancy = billings.vacancy(a)
        assertThat(vacancy.periods).containsExactly(period("2019-04-01", "2019-06-30"))
        assertMoney(vacancy.total, "150")
        assertMoney(billings.of(m2).total, "400")
    }

    @Test
    fun s6RoundingUpOfThirds() {
        scenario.landlord()
        val tenants = listOf("M1", "M2", "M3").map { name ->
            scenario.tenant(name).also { scenario.contract(scenario.flat(name, 50), it, 1) }
        }
        scenario.generalInvoice("Linear", "1000", SplitAlgorithmType.Linear)

        val billings = billingService.createBillings(Year.of(2019), Locale.GERMAN, rounded = true)

        // 1000 / 3 = 333.333... rounded up to 333.34
        for (tenant in tenants) {
            assertThat(billings.of(tenant).total.amount).isEqualByComparingTo(BigDecimal("333.34"))
        }
    }

    @Test
    fun s7InvoicesOutsideOfYearYieldEmptyBillings() {
        val house = s1House(withInvoices = false)
        val c = scenario.flat("C", 50)
        val m4 = scenario.tenant("M4")
        scenario.contract(c, m4, 1)
        // only invoices of 2018 exist, so nothing is requested for 2019
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea, "2018-01-01", "2018-12-31")

        val billings = billings()

        assertThat(billings).hasSize(3)
        for (tenant in listOf(house.m1, house.m2, m4)) {
            assertThat(billings.of(tenant).entries).isEmpty()
            assertMoney(billings.of(tenant).total, "0")
        }
    }

    @Test
    fun s8NoLandlordForYear() {
        scenario.landlord(2014, 2016)
        val a = scenario.flat("A", 60)
        scenario.contract(a, scenario.tenant("M1"), 1)

        assertThatThrownBy { billings() }.isInstanceOf(NoLandlordFoundException::class.java)
    }

    @Test
    fun s9FlatWithoutAnyContractIsBilledAsVacancy() {
        val house = s1House(withInvoices = false)
        val c = scenario.flat("C", 50)
        scenario.generalInvoice("Fläche", "1500", SplitAlgorithmType.ByArea)
        scenario.generalInvoice("Linear", "300", SplitAlgorithmType.Linear)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)

        val billings = billings()

        val m1 = billings.of(house.m1)
        val m2 = billings.of(house.m2)
        val vacancy = billings.vacancy(c)
        // Fläche: area 60 + 40 + 50 = 150 -> 1500 * 60/150 = 600, 1500 * 40/150 = 400, 1500 * 50/150 = 500
        assertMoney(m1.entry("Fläche").proportionalPrice, "600")
        assertMoney(m2.entry("Fläche").proportionalPrice, "400")
        assertMoney(vacancy.entry("Fläche").proportionalPrice, "500")
        // Linear: 300 / 3 flats
        assertMoney(m1.entry("Linear").proportionalPrice, "100")
        assertMoney(m2.entry("Linear").proportionalPrice, "100")
        assertMoney(vacancy.entry("Linear").proportionalPrice, "100")
        // Personen: person months M1 24, M2 12, vacancy 0 -> 300 * 24/36 = 200, 300 * 12/36 = 100, no entry for the vacancy
        assertMoney(m1.entry("Personen").proportionalPrice, "200")
        assertMoney(m2.entry("Personen").proportionalPrice, "100")
        assertThat(vacancy.entries.map { it.invoice.description }).doesNotContain("Personen")
        assertThat(vacancy.periods).containsExactly(year2019())
        assertValue(m1.entry("Fläche").totalValue, "150")
        assertValue(m1.entry("Linear").totalValue, "3")
    }

    @Test
    fun s13FlatsWithoutAnyContractShareByVacancyMonths() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)

        val billings = billings()

        // no person months at all, so the weight is the vacancy months: A 12, B 12 -> 300 * 12/24 = 150 each
        assertThat(billings).hasSize(2)
        for (flat in listOf(a, b)) {
            val entry = billings.vacancy(flat).entry("Personen")
            assertMoney(entry.proportionalPrice, "150")
            // person-month rule: vacancies carry no person months
            assertValue(entry.totalValue, "0")
            assertValue(entry.proportionalValue, "0")
        }
    }

    @Test
    fun s10TenantChangeInMiddleOfMonth() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        val m3 = scenario.tenant("M3")
        scenario.contract(a, m1, 2)
        scenario.contract(b, m2, 1, end = "2019-07-16")
        scenario.contract(b, m3, 1, start = "2019-07-17")
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)

        val billings = billings()

        // M2: 400 * (6 + 16/31)/12 = 80800/372 = 217.204301, M3: 400 * (5 + 15/31)/12 = 68000/372 = 182.795699
        val amountM2 = billings.of(m2).entry("Fläche").proportionalPrice
        val amountM3 = billings.of(m3).entry("Fläche").proportionalPrice
        assertMoney(amountM2, "217.204301")
        assertMoney(amountM3, "182.795699")
        assertMoney(amountM2 + amountM3, "400.000000")
        assertMoney(billings.of(m1).entry("Fläche").proportionalPrice, "600")
    }

    @Test
    fun s12TenantWithTwoContractsWithDifferentPersonCounts() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 2, end = "2019-06-30")
        scenario.contract(a, m1, 3, start = "2019-07-01")
        scenario.contract(b, m2, 1)
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)

        val billings = billings()

        assertThat(billings).hasSize(2)
        val m1Billing = billings.of(m1)
        assertThat(m1Billing.periods).containsExactly(year2019())
        // Fläche: 1000 * 60/100 * 6/12 per contract = 300 + 300
        assertMoney(m1Billing.entry("Fläche").proportionalPrice, "600")
        assertValue(m1Billing.entry("Fläche").proportionalValue, "60")
        // Personen: person months M1 2 * 6 + 3 * 6 = 30, M2 1 * 12 = 12, sum 42 -> 300 * 30/42 = 214.285714, 300 * 12/42 = 85.714286
        assertMoney(m1Billing.entry("Personen").proportionalPrice, "214.285714")
        assertValue(m1Billing.entry("Personen").proportionalValue, "30")
        assertValue(m1Billing.entry("Personen").totalValue, "42")
        assertMoney(billings.of(m2).entry("Personen").proportionalPrice, "85.714286")
    }

    @Test
    fun s14SingleContractInHouseWithVacantFlat() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        scenario.contract(a, m1, 2)
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)

        val billings = billings()

        assertThat(billings).hasSize(2)
        val vacancy = billings.vacancy(b)
        // Fläche: 1000 * 60/100 = 600, 1000 * 40/100 = 400
        assertMoney(billings.of(m1).entry("Fläche").proportionalPrice, "600")
        assertMoney(vacancy.entry("Fläche").proportionalPrice, "400")
        // Personen: person months M1 24, vacancy 0 -> M1 bears everything, no entry for the vacancy
        assertMoney(billings.of(m1).entry("Personen").proportionalPrice, "300")
        assertThat(vacancy.entries.map { it.invoice.description }).doesNotContain("Personen")
    }

    @Test
    fun s15SingleContractInSingleFlatWithVacancy() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val m1 = scenario.tenant("M1")
        scenario.contract(a, m1, 2, end = "2019-06-30")
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)

        val billings = billings()

        // only one flat: 1000 * 60/60 * 6/12 = 500 each for M1 (Jan-Jun) and the vacancy (Jul-Dec)
        assertThat(billings).hasSize(2)
        assertMoney(billings.of(m1).total, "500")
        assertMoney(billings.vacancy(a).total, "500")
        assertThat(billings.vacancy(a).periods).containsExactly(period("2019-07-01", "2019-12-31"))
    }

    @Test
    fun s16PersonInvoiceEndsBeforeTenantMovesIn() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        val m3 = scenario.tenant("M3")
        scenario.contract(a, m1, 2)
        scenario.contract(b, m2, 1, end = "2019-06-30")
        scenario.contract(b, m3, 1, start = "2019-07-01")
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons, "2019-01-01", "2019-06-30")

        val billings = billings()

        // person months within Jan-Jun: M1 2 * 6 = 12, M2 1 * 6 = 6, M3 0 -> 300 * 12/18 = 200, 300 * 6/18 = 100
        assertMoney(billings.of(m1).entry("Personen").proportionalPrice, "200")
        assertMoney(billings.of(m2).entry("Personen").proportionalPrice, "100")
        assertThat(billings.of(m3).entries).isEmpty()
    }

    @Test
    fun s17PersonInvoiceAcrossYearsIsBilledOnce() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 2, "2018-01-01", "2019-12-31")
        scenario.contract(b, m2, 1, "2018-01-01", "2019-12-31")
        scenario.generalInvoice("Personen", "1200", SplitAlgorithmType.ByPersons, "2018-07-01", "2019-06-30")

        val entries = listOf(2018, 2019).flatMap { year ->
            val billings = billings(year)
            val m1Entry = billings.of(m1).entry("Personen")
            val m2Entry = billings.of(m2).entry("Personen")
            // 6 of the 12 invoice months are in each year: 1200 * 6/12 = 600
            // person months per year: M1 2 * 6 = 12, M2 1 * 6 = 6 -> 600 * 12/18 = 400, 600 * 6/18 = 200
            assertMoney(m1Entry.proportionalPrice, "400")
            assertMoney(m2Entry.proportionalPrice, "200")
            assertValue(m1Entry.totalValue, "18")
            assertValue(m1Entry.proportionalValue, "12")
            assertValue(m2Entry.proportionalValue, "6")
            listOf(m1Entry, m2Entry)
        }

        assertMoney(entries.map { it.proportionalPrice }.reduce { sum, price -> sum + price }, "1200")
    }

    @Test
    fun s18PersonInvoiceAfterAllTenantsMovedOut() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 2, end = "2019-06-30")
        scenario.contract(b, m2, 1, end = "2019-06-30")
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons, "2019-07-01", "2019-12-31")

        val billings = billings()

        // nobody lives in the house during the invoice: vacancy months A 6, B 6 -> 300 * 6/12 = 150 each
        assertMoney(billings.vacancy(a).entry("Personen").proportionalPrice, "150")
        assertMoney(billings.vacancy(b).entry("Personen").proportionalPrice, "150")
        assertThat(billings.of(m1).entries).isEmpty()
        assertThat(billings.of(m2).entries).isEmpty()
    }

    @Test
    fun s19PersonInvoiceAcrossYearsInVacantHouse() {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        scenario.generalInvoice("Personen", "1200", SplitAlgorithmType.ByPersons, "2018-07-01", "2019-06-30")

        val billings = billings()

        // 6 of the 12 invoice months are in 2019: 1200 * 6/12 = 600, vacancy months A 6, B 6 -> 600 * 6/12 = 300 each
        assertMoney(billings.vacancy(a).entry("Personen").proportionalPrice, "300")
        assertMoney(billings.vacancy(b).entry("Personen").proportionalPrice, "300")
    }

    @Test
    fun s20ContractInvoiceAcrossYearsIsBilledOnce() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2, "2018-01-01", "2019-12-31")
        scenario.contractInvoice("Heizung", "1200", contract, "2018-07-01", "2019-06-30")

        // 6 of the 12 invoice months are in each year: 1200 * 6/12 = 600
        assertMoney(billings(2018).of(m1).entry("Heizung").proportionalPrice, "600")
        assertMoney(billings(2019).of(m1).entry("Heizung").proportionalPrice, "600")
    }

    @Test
    fun s21ContractInvoiceAcrossYearsWithContractEndingInFirstYear() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2, "2018-01-01", "2018-12-31")
        scenario.contractInvoice("Heizung", "1200", contract, "2018-07-01", "2019-06-30")

        // the contract touches the invoice only in 2018, so 2018 bears all 12 months: 1200 * 12/12 = 1200, nothing left for 2019
        assertMoney(billings(2018).of(m1).entry("Heizung").proportionalPrice, "1200")
        assertThat(billings(2019).map { it.tenant.id }).doesNotContain(m1.id)
    }

    @Test
    fun s22ContractInvoiceIsLongerThanContract() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2, "2019-01-01", "2019-05-31")
        scenario.contractInvoice("Heizung", "120", contract)

        // the contract touches the invoice only in 2019, so 2019 bears all 12 months: 120 * 12/12 = 120
        assertMoney(billings().of(m1).entry("Heizung").proportionalPrice, "120")
    }

    @Test
    fun s23ContractEndsWithinInvoiceAcrossYears() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2, "2018-01-01", "2019-03-31")
        scenario.contractInvoice("Heizung", "1200", contract, "2018-07-01", "2019-06-30")

        // 2018 bears Jul-Dec: 1200 * 6/12 = 600; 2019 is the last year and also bears Apr-Jun after the contract: 1200 * (3 + 3)/12 = 600
        assertMoney(billings(2018).of(m1).entry("Heizung").proportionalPrice, "600")
        assertMoney(billings(2019).of(m1).entry("Heizung").proportionalPrice, "600")
    }

    @Test
    fun s24ContractStartsWithinInvoiceAcrossYears() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2, "2018-10-01", "2019-12-31")
        scenario.contractInvoice("Heizung", "1200", contract, "2018-07-01", "2019-06-30")

        // 2018 is the first year and also bears Jul-Sep before the contract: 1200 * (3 + 3)/12 = 600; 2019 bears Jan-Jun: 1200 * 6/12 = 600
        assertMoney(billings(2018).of(m1).entry("Heizung").proportionalPrice, "600")
        assertMoney(billings(2019).of(m1).entry("Heizung").proportionalPrice, "600")
    }

    @Test
    fun s25ContractStartsInSecondYearOfInvoice() {
        scenario.landlord()
        val m1 = scenario.tenant("M1")
        val contract = scenario.contract(scenario.flat("A", 60), m1, 2)
        scenario.contractInvoice("Heizung", "1200", contract, "2018-07-01", "2019-06-30")

        // the contract touches the invoice only in 2019, so 2019 bears all 12 months: 1200 * 12/12 = 1200
        assertThat(billings(2018).map { it.tenant.id }).doesNotContain(m1.id)
        assertMoney(billings(2019).of(m1).entry("Heizung").proportionalPrice, "1200")
    }
}
