package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.net.URI
import java.util.Locale

@IntegrationTest
@WithMockUser
class ErrorMessageTest @Autowired constructor(
    private val mockMvc: MockMvc,
    flatService: FlatService,
    tenantService: TenantService,
    contractService: ContractService,
    invoiceService: InvoiceService,
    landlordService: LandlordService,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @Test
    fun `creating a contract invoice outside of the contract period shows the reason`() {
        val contract = scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2, "2018-01-01", "2018-12-31")

        val target = submitContractInvoice("/invoices/create", contract.id)

        mockMvc.perform(get(target)).andExpect(status().isOk).andExpect(content().string(containsString(OUTSIDE_OF_CONTRACT)))
    }

    @Test
    fun `editing an invoice to a contract outside of its period shows the reason`() {
        val contract = scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2, "2018-01-01", "2018-12-31")
        val invoice = scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea)

        val target = submitContractInvoice("/invoices/edit/${invoice.id}", contract.id)

        mockMvc.perform(get(target)).andExpect(status().isOk).andExpect(content().string(containsString(OUTSIDE_OF_CONTRACT)))
    }

    @Test
    fun `invoice pages show no error by default`() {
        val invoice = scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea)

        for (page in listOf("/invoices", "/invoices/show/${invoice.id}")) {
            mockMvc.perform(get(page)).andExpect(status().isOk).andExpect(content().string(not(containsString(ERROR_BLOCK))))
        }
    }

    @Test
    fun `landlord list shows an error after a failed creation`() {
        mockMvc.perform(get("/landlords?error=create")).andExpect(status().isOk).andExpect(content().string(containsString(LANDLORD_NOT_CREATED)))
    }

    @Test
    fun `landlord page shows an error after a failed edit`() {
        val landlord = scenario.landlord()

        mockMvc.perform(get("/landlords/show/${landlord.id}?error=edit")).andExpect(status().isOk).andExpect(content().string(containsString(LANDLORD_NOT_SAVED)))
    }

    @Test
    fun `landlord pages show no error by default`() {
        val landlord = scenario.landlord()

        for (page in listOf("/landlords", "/landlords/create", "/landlords/show/${landlord.id}")) {
            mockMvc.perform(get(page)).andExpect(status().isOk).andExpect(content().string(not(containsString(ERROR_BLOCK))))
        }
    }

    /** Submits the invoice form for 2019 and returns the URL it redirects to. */
    private fun submitContractInvoice(url: String, contractId: Long): URI {
        val location = mockMvc.perform(
            post(url)
                .with(csrf())
                .locale(Locale.GERMAN)
                .param("description", "Heizung")
                .param("price", "10000")
                .param("type", "Contract")
                .param("contract", contractId.toString())
                .param("order", "0")
                .param("start", "2019-01-01")
                .param("end", "2019-12-31"),
        ).andExpect(status().is3xxRedirection).andReturn().response.redirectedUrl
        // a servlet container decodes "+" in the query as a space, MockMvc does not
        return URI.create(checkNotNull(location).replace("+", "%20"))
    }

    private companion object {
        const val ERROR_BLOCK = "alert-danger"
        const val OUTSIDE_OF_CONTRACT = "Der Zeitraum der Rechnung überschneidet sich nicht mit dem Zeitraum des Mietvertrags."
        const val LANDLORD_NOT_CREATED = "Beim Anlegen des Vermieters ist ein Fehler aufgetreten."
        const val LANDLORD_NOT_SAVED = "Beim Speichern des Vermieters ist ein Fehler aufgetreten."
    }
}
