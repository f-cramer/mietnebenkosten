package de.cramer.nebenkosten.repositories

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class OverlappingSpecificationTest @Autowired constructor(
    private val flatService: FlatService,
    private val tenantService: TenantService,
    private val contractService: ContractService,
    private val invoiceService: InvoiceService,
    private val landlordService: LandlordService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    // Abrechnungszeitraum ist 2019-01-01..2019-12-31. Der Vertragsbeginn wird je Fall einzeln angelegt, weil sich Verträge in einer Wohnung nicht überlappen dürfen.
    @ParameterizedTest(name = "Vertrag {0}..{1} -> enthalten: {2}")
    @CsvSource(
        "2018-01-01, 2019-01-01, true",
        "2019-12-31, , true",
        "2018-01-01, 2018-12-31, false",
        "2020-01-01, , false",
    )
    fun contractsOverlappingPeriodAreFoundByFlat(start: String, end: String?, expected: Boolean) {
        val a = scenario.flat("A", 50)
        val b = scenario.flat("B", 50)
        val tenant = scenario.tenant("Mieter")
        val contractInA = scenario.contract(a, tenant, 1, start, end)
        val contractInB = scenario.contract(b, tenant, 1, start, end)

        val found = contractService.getContractsByFlatAndPeriod(a, year2019())

        assertThat(found.map { it.id }.contains(contractInA.id)).isEqualTo(expected)
        assertThat(found.map { it.id }).doesNotContain(contractInB.id)
    }

    @Test
    fun invoicesOverlappingPeriodAreFound() {
        val endsOnFirstDay = scenario.generalInvoice("Ende am Starttag", "1", SplitAlgorithmType.ByArea, "2018-01-01", "2019-01-01")
        val startsOnLastDay = scenario.generalInvoice("Start am Endtag", "1", SplitAlgorithmType.ByArea, "2019-12-31", "2020-12-31")
        val before = scenario.generalInvoice("Davor", "1", SplitAlgorithmType.ByArea, "2018-01-01", "2018-12-31")
        val after = scenario.generalInvoice("Danach", "1", SplitAlgorithmType.ByArea, "2020-01-01", "2020-12-31")

        val found = invoiceService.getInvoicesByTimePeriod(year2019()).map { it.id }

        assertThat(found).contains(endsOnFirstDay.id, startsOnLastDay.id)
        assertThat(found).doesNotContain(before.id, after.id)
    }

    @Test
    fun landlordsOverlappingPeriodAreFound() {
        val past = scenario.landlord(2014, 2016)
        val openFrom2017 = scenario.landlord(2017, null)
        val only2019 = scenario.landlord(2019, 2019)
        val future = scenario.landlord(2020, null)

        val found = landlordService.getLandlordsByTimePeriod(year2019()).map { it.id }

        assertThat(found).contains(openFrom2017.id, only2019.id)
        assertThat(found).doesNotContain(past.id, future.id)
    }
}
