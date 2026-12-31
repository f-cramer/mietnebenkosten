package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.security.AppOidcUser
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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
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

    @ParameterizedTest
    @CsvSource(
        "contracts, Beim Anlegen des Mietvertrags ist ein Fehler aufgetreten.",
        "invoices, Beim Anlegen der Rechnung ist ein Fehler aufgetreten.",
        "flats, Beim Anlegen der Wohnung ist ein Fehler aufgetreten.",
        "tenants, Beim Anlegen des Mieters ist ein Fehler aufgetreten.",
        "landlords, Beim Anlegen des Vermieters ist ein Fehler aufgetreten.",
    )
    fun `list shows an error after a failed creation`(type: String, message: String) {
        show("/$type?error=create").andExpect(content().string(containsString(message)))
    }

    @ParameterizedTest
    @CsvSource(
        "contracts, edit, Beim Speichern des Mietvertrags ist ein Fehler aufgetreten.",
        "contracts, badRequest, Beim Speichern des Mietvertrags ist ein Fehler aufgetreten.",
        "contracts, delete, Beim Löschen des Mietvertrags ist ein Fehler aufgetreten.",
        "invoices, edit, Beim Speichern der Rechnung ist ein Fehler aufgetreten.",
        "invoices, badRequest, Beim Speichern der Rechnung ist ein Fehler aufgetreten.",
        "invoices, delete, Beim Löschen der Rechnung ist ein Fehler aufgetreten.",
        "flats, edit, Beim Speichern der Wohnung ist ein Fehler aufgetreten.",
        "flats, delete, Beim Löschen der Wohnung ist ein Fehler aufgetreten.",
        "tenants, edit, Beim Speichern des Mieters ist ein Fehler aufgetreten.",
        "tenants, delete, Beim Löschen des Mieters ist ein Fehler aufgetreten.",
        "landlords, edit, Beim Speichern des Vermieters ist ein Fehler aufgetreten.",
        "landlords, delete, Beim Löschen des Vermieters ist ein Fehler aufgetreten.",
    )
    fun `detail page shows an error after a failed change`(type: String, error: String, message: String) {
        show("${detailPage(type)}?error=$error").andExpect(content().string(containsString(message)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["contracts", "invoices", "flats", "tenants", "landlords"])
    fun `pages show no error by default`(type: String) {
        for (page in listOf("/$type", "/$type/create", detailPage(type))) {
            show(page).andExpect(content().string(not(containsString(ERROR_BLOCK))))
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["contracts", "invoices", "flats", "tenants", "landlords"])
    fun `unknown text in the URL is never shown`(type: String) {
        for (page in listOf("/$type?error=create", "${detailPage(type)}?error=edit", "${detailPage(type)}?error=delete")) {
            show("$page&errorMessage=technisch")
                .andExpect(content().string(containsString(ERROR_BLOCK)))
                .andExpect(content().string(not(containsString("technisch"))))
        }
    }

    @ParameterizedTest
    @CsvSource(
        "error.contract.flatAlreadyInUse, Die Wohnung ist in diesem Zeitraum bereits vermietet.",
        "error.contract.invoiceOutsideOfContract, Eine vorhandene Rechnung dieses Mietvertrags liegt nicht im neuen Zeitraum.",
        "error.invoice.outsideOfContract, Der Zeitraum der Rechnung überschneidet sich nicht mit dem Zeitraum des Mietvertrags.",
        "error.invoice.missingEnd, Das Enddatum fehlt.",
        "error.invoice.missingSplitAlgorithm, Die Aufteilung fehlt.",
        "error.invoice.missingContract, Der Mietvertrag fehlt.",
        "error.period.startAfterEnd, Das Ende darf nicht vor dem Start liegen.",
    )
    fun `known reasons are shown below the general message`(key: String, reason: String) {
        for (page in listOf("/invoices?error=create", "${detailPage("contracts")}?error=edit")) {
            show("$page&errorMessage=$key").andExpect(content().string(containsString(reason)))
        }
    }

    @Test
    fun `creating a contract for an occupied flat shows the reason`() {
        val flat = scenario.flat("A", 60)
        scenario.contract(flat, scenario.tenant("M1"), 2)
        val tenant = scenario.tenant("M2")

        submit(contractForm("/contracts/create", flat.id, tenant.id, "2019-06-01", "2019-12-31"))
            .andExpect(content().string(containsString("Beim Anlegen des Mietvertrags ist ein Fehler aufgetreten.")))
            .andExpect(content().string(containsString("Die Wohnung ist in diesem Zeitraum bereits vermietet.")))
    }

    @Test
    fun `moving a contract away from its invoice shows the reason`() {
        val flat = scenario.flat("A", 60)
        val tenant = scenario.tenant("M1")
        val contract = scenario.contract(flat, tenant, 2)
        scenario.contractInvoice("Heizung", "100", contract, "2019-07-01", "2019-12-31")

        submit(contractForm("/contracts/edit/${contract.id}", flat.id, tenant.id, "2019-01-01", "2019-06-30"))
            .andExpect(content().string(containsString("Beim Speichern des Mietvertrags ist ein Fehler aufgetreten.")))
            .andExpect(content().string(containsString("Eine vorhandene Rechnung dieses Mietvertrags liegt nicht im neuen Zeitraum.")))
    }

    @Test
    fun `creating a contract invoice outside of the contract period shows the reason`() {
        val contract = scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2, "2018-01-01", "2018-12-31")

        submit(contractInvoiceForm("/invoices/create", contract.id))
            .andExpect(content().string(containsString("Beim Anlegen der Rechnung ist ein Fehler aufgetreten.")))
            .andExpect(content().string(containsString(OUTSIDE_OF_CONTRACT)))
    }

    @Test
    fun `editing an invoice to a contract outside of its period shows the reason`() {
        val contract = scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2, "2018-01-01", "2018-12-31")
        val invoice = scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea)

        submit(contractInvoiceForm("/invoices/edit/${invoice.id}", contract.id))
            .andExpect(content().string(containsString("Beim Speichern der Rechnung ist ein Fehler aufgetreten.")))
            .andExpect(content().string(containsString(OUTSIDE_OF_CONTRACT)))
    }

    @Test
    fun `year dialog keeps the parameters of the page but not the error`() {
        // the dialog is only rendered for a real AppOidcUser, which @WithMockUser does not provide
        val oidcUser = AppOidcUser("test", OidcIdToken.withTokenValue("token").subject("sub").build(), null)
        val request = get("/tenants?includeHidden=true&error=create&errorMessage=error.period.startAfterEnd").with(oidcLogin().oidcUser(oidcUser))

        mockMvc.perform(request)
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("settings-dialog")))
            .andExpect(content().string(containsString("""<input type="hidden" name="includeHidden" value="true">""")))
            .andExpect(content().string(not(containsString("""name="error""""))))
            .andExpect(content().string(not(containsString("""name="errorMessage""""))))
            .andExpect(content().string(not(containsString("error.period.startAfterEnd"))))
    }

    /** Creates an entity of the [type] and returns the path of its page. */
    private fun detailPage(type: String): String {
        val id = when (type) {
            "contracts" -> scenario.contract(scenario.flat("A", 60), scenario.tenant("M1"), 2).id
            "invoices" -> scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea).id
            "flats" -> scenario.flat("A", 60).id
            "tenants" -> scenario.tenant("M1").id
            "landlords" -> scenario.landlord().id
            else -> error("unknown type $type")
        }
        return "/$type/show/$id"
    }

    private fun show(url: String): ResultActions =
        mockMvc.perform(get(url).locale(Locale.GERMAN)).andExpect(status().isOk)

    /** Submits the form and shows the page it redirects to. */
    private fun submit(form: MockHttpServletRequestBuilder): ResultActions {
        val location = mockMvc.perform(form.with(csrf()).locale(Locale.GERMAN))
            .andExpect(status().is3xxRedirection)
            .andReturn().response.redirectedUrl
        return show(checkNotNull(location))
    }

    private fun contractForm(url: String, flatId: Long, tenantId: Long, start: String, end: String) = post(url)
        .param("flat", flatId.toString())
        .param("tenant", tenantId.toString())
        .param("persons", "1")
        .param("start", start)
        .param("end", end)

    private fun contractInvoiceForm(url: String, contractId: Long) = post(url)
        .param("description", "Heizung")
        .param("price", "10000")
        .param("type", "Contract")
        .param("contract", contractId.toString())
        .param("order", "0")
        .param("start", "2019-01-01")
        .param("end", "2019-12-31")

    private companion object {
        const val ERROR_BLOCK = "alert-danger"
        const val OUTSIDE_OF_CONTRACT = "Der Zeitraum der Rechnung überschneidet sich nicht mit dem Zeitraum des Mietvertrags."
    }
}
