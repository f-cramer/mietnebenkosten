package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
@WithMockUser
class BillingExportTest @Autowired constructor(
    private val mockMvc: MockMvc,
    flatService: FlatService,
    tenantService: TenantService,
    contractService: ContractService,
    invoiceService: InvoiceService,
    landlordService: LandlordService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    /** S1: A = 60 m2 with M1 (2 persons), B = 40 m2 with M2 (1 person), all of 2019, three standard invoices. Returns M1's id. */
    private fun s1(): Long {
        scenario.landlord()
        val a = scenario.flat("A", 60)
        val b = scenario.flat("B", 40)
        val m1 = scenario.tenant("M1")
        val m2 = scenario.tenant("M2")
        scenario.contract(a, m1, 2)
        scenario.contract(b, m2, 1)
        scenario.generalInvoice("Fläche", "1000", SplitAlgorithmType.ByArea)
        scenario.generalInvoice("Personen", "300", SplitAlgorithmType.ByPersons)
        scenario.generalInvoice("Linear", "100", SplitAlgorithmType.Linear)
        return m1.id
    }

    @Test
    fun `export returns a PDF`() {
        val tenantId = s1()

        val body = mockMvc.perform(get("/billings/export?tenant=$tenantId&year=2019"))
            .andExpect(status().isOk)
            .andReturn().response

        assertThat(body.contentType).isEqualTo(MediaType.APPLICATION_PDF_VALUE)
        assertThat(String(body.contentAsByteArray, Charsets.ISO_8859_1)).startsWith("%PDF")
    }

    @Test
    fun `export of an unknown tenant returns 404`() {
        s1()

        mockMvc.perform(get("/billings/export?tenant=999999&year=2019")).andExpect(status().isNotFound)
    }

    @Test
    fun `show of an unknown tenant returns 404`() {
        s1()

        mockMvc.perform(get("/billings/show?tenant=999999&year=2019")).andExpect(status().isNotFound)
    }
}
