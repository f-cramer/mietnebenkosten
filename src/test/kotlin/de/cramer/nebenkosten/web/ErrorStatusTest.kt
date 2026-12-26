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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.util.LinkedMultiValueMap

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
    fun `editing a contract into an overlapping one via REST returns 409`() {
        val flat = scenario.flat("A", 60)
        val tenant = scenario.tenant("M1")
        val contract = scenario.contract(flat, tenant, 2)
        scenario.contract(flat, scenario.tenant("M2"), 1, "2020-01-01", "2020-12-31")

        mockMvc.perform(
            post("/api/contracts/${contract.id}")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"flatId":${flat.id},"tenantId":${tenant.id},"persons":2,"start":"2019-01-01","end":"2020-01-31"}"""),
        ).andExpect(status().isConflict)
    }

    @Test
    fun `invalid year parameter returns 400`() {
        mockMvc.perform(get("/flats?year=abc")).andExpect(status().isBadRequest)
    }

    @Test
    fun `invoice with start after end via REST returns 400`() {
        mockMvc.perform(
            put("/api/invoices")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"description":"Wasser","priceInCent":1000,"type":"General","splitAlgorithmType":"ByArea","order":0,""" +
                        """"start":"2019-12-31","end":"2019-01-01"}""",
                ),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `invoice without end via REST returns 400`() {
        mockMvc.perform(
            put("/api/invoices")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"description":"Wasser","priceInCent":1000,"type":"General","splitAlgorithmType":"ByArea","order":0,"start":"2019-01-01"}"""),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `general invoice without split algorithm via REST returns 400`() {
        mockMvc.perform(
            put("/api/invoices")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"description":"Wasser","priceInCent":1000,"type":"General","splitAlgorithmType":null,"order":0,""" +
                        """"start":"2019-01-01","end":"2019-12-31"}""",
                ),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `contract invoice outside of the contract period via REST returns 400`() {
        val contract = scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2, "2019-01-01", "2019-06-30")

        mockMvc.perform(
            put("/api/invoices")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"description":"Heizung","priceInCent":1000,"type":"Contract","contract":${contract.id},"order":0,""" +
                        """"start":"2019-07-01","end":"2019-12-31"}""",
                ),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `contract with start after end via REST returns 400`() {
        val flat = scenario.flat("A", 60)
        val tenant = scenario.tenant("M1")

        mockMvc.perform(
            put("/api/contracts")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"flatId":${flat.id},"tenantId":${tenant.id},"persons":1,"start":"2019-12-31","end":"2019-01-01"}"""),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `landlord with start after end via REST returns 400`() {
        mockMvc.perform(
            put("/api/landlords")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(landlordJson(start = 2020, end = 2019)),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `editing a landlord with start after end via REST returns 400`() {
        val landlord = scenario.landlord()

        mockMvc.perform(
            post("/api/landlords/${landlord.id}")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(landlordJson(start = 2020, end = 2019)),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `creating a contract with start after end via form redirects with error`() {
        val flat = scenario.flat("A", 60)
        val tenant = scenario.tenant("M1")

        // redirectAttributes["error"] adds a normal redirect attribute (no flash attribute), so it ends up in the URL
        mockMvc.perform(
            post("/contracts/create")
                .with(csrf())
                .param("flat", flat.id.toString())
                .param("tenant", tenant.id.toString())
                .param("persons", "1")
                .param("start", "2019-12-31")
                .param("end", "2019-01-01"),
        ).andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/contracts?error=create&errorMessage=error.period.startAfterEnd"))
    }

    @Test
    fun `creating a landlord with start after end via form redirects with error`() {
        mockMvc.perform(
            post("/landlords/create")
                .with(csrf())
                .params(landlordParams(start = "2020", end = "2019")),
        ).andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/landlords?error=create&errorMessage=error.period.startAfterEnd"))
    }

    @Test
    fun `editing a landlord with start after end via form redirects with error`() {
        val landlord = scenario.landlord()

        mockMvc.perform(
            post("/landlords/edit/${landlord.id}")
                .with(csrf())
                .params(landlordParams(start = "2020", end = "2019")),
        ).andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/landlords/show/${landlord.id}?error=edit&errorMessage=error.period.startAfterEnd"))
    }

    @Test
    fun `failed editing of a flat via form redirects to the flat`() {
        // there is no flat with this id, so editing it fails
        mockMvc.perform(
            post("/flats/edit/999999")
                .with(csrf())
                .param("name", "Erdgeschoss")
                .param("area", "60")
                .param("order", "0"),
        ).andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/flats/show/999999?error=edit&errorMessage="))
    }

    private fun landlordJson(start: Int, end: Int) =
        """{"firstName":"Erika","lastName":"Muster","street":"Hauptstrasse","houseNumber":1,"zipCode":"12345","city":"Musterstadt",""" +
            """"iban":"DE02120300000000202051","start":"$start","end":"$end"}"""

    private fun landlordParams(start: String, end: String) = LinkedMultiValueMap<String, String>().apply {
        mapOf(
            "firstName" to "Erika",
            "lastName" to "Muster",
            "street" to "Hauptstrasse",
            "houseNumber" to "1",
            "zipCode" to "12345",
            "city" to "Musterstadt",
            "iban" to "DE02120300000000202051",
            "start" to start,
            "end" to end,
        ).forEach { (key, value) -> add(key, value) }
    }
}
