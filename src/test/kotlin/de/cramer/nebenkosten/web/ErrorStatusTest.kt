package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
@WithMockUser
class ErrorStatusTest @Autowired constructor(
    private val mockMvc: MockMvc,
    flatService: FlatService,
    tenantService: TenantService,
    contractService: ContractService,
    invoiceService: InvoiceService,
    landlordService: LandlordService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @Test
    fun `unknown flat via REST returns 404`() {
        mockMvc.perform(get("/api/flats/999999")).andExpect(status().isNotFound)
    }

    @Test
    fun `creating an overlapping contract via REST returns 409`() {
        val flat = scenario.flat("A", 60)
        val first = scenario.tenant("M1")
        val second = scenario.tenant("M2")
        scenario.contract(flat, first, 2)

        mockMvc.perform(
            put("/api/contracts")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"flatId":${flat.id},"tenantId":${second.id},"persons":1,"start":"2019-03-01","end":"2019-12-31"}"""),
        ).andExpect(status().isConflict)
    }

    @Test
    fun `invalid year parameter returns 400`() {
        mockMvc.perform(get("/flats?year=abc")).andExpect(status().isBadRequest)
    }
}
