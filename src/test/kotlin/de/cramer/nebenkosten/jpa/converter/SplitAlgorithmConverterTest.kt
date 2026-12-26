package de.cramer.nebenkosten.jpa.converter

import de.cramer.nebenkosten.entities.ByAreaSplitAlgorithm
import de.cramer.nebenkosten.entities.ByPersonsSplitAlgorithm
import de.cramer.nebenkosten.entities.GeneralInvoice
import de.cramer.nebenkosten.entities.LinearSplitAlgorithm
import de.cramer.nebenkosten.entities.SimplePersonFallback
import de.cramer.nebenkosten.entities.SplitAlgorithm
import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

@IntegrationTest
class SplitAlgorithmConverterTest @Autowired constructor(
    flatService: FlatService,
    tenantService: TenantService,
    contractService: ContractService,
    private val invoiceService: InvoiceService,
    landlordService: LandlordService,
    private val entityManager: EntityManager,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @Test
    fun byAreaSurvivesRoundTrip() {
        assertThat(roundTrip(SplitAlgorithmType.ByArea)).isEqualTo(ByAreaSplitAlgorithm)
    }

    @Test
    fun linearSurvivesRoundTrip() {
        assertThat(roundTrip(SplitAlgorithmType.Linear)).isEqualTo(LinearSplitAlgorithm)
    }

    @Test
    fun byPersonsSurvivesRoundTrip() {
        assertThat(roundTrip(SplitAlgorithmType.ByPersons)).isEqualTo(ByPersonsSplitAlgorithm(SimplePersonFallback(0)))
    }

    private fun roundTrip(type: SplitAlgorithmType): SplitAlgorithm {
        val id = scenario.generalInvoice("Rechnung", "10", type).id
        entityManager.flush()
        entityManager.clear()
        return (invoiceService.getInvoice(id) as GeneralInvoice).splitAlgorithm
    }
}
