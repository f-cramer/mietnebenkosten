package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.repositories.ContractRepository
import de.cramer.nebenkosten.repositories.FlatRepository
import de.cramer.nebenkosten.repositories.InvoiceRepository
import de.cramer.nebenkosten.repositories.LandlordRepository
import de.cramer.nebenkosten.repositories.TenantRepository
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.Scenario
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

// Runs without a test transaction, so that updates and deletes reach the database within the request and fail there.
// Nothing is rolled back, so the cleanup in tearDown is essential for the other test classes.
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@WithMockUser
class TechnicalErrorRedirectTest @Autowired constructor(
    private val mockMvc: MockMvc,
    flatService: FlatService,
    tenantService: TenantService,
    contractService: ContractService,
    invoiceService: InvoiceService,
    landlordService: LandlordService,
    private val invoiceRepository: InvoiceRepository,
    private val contractRepository: ContractRepository,
    private val flatRepository: FlatRepository,
    private val tenantRepository: TenantRepository,
    private val landlordRepository: LandlordRepository,
) {
    private val scenario = Scenario(flatService, tenantService, contractService, invoiceService, landlordService)

    @AfterEach
    fun tearDown() {
        invoiceRepository.deleteAll()
        contractRepository.deleteAll()
        flatRepository.deleteAll()
        tenantRepository.deleteAll()
        landlordRepository.deleteAll()
    }

    @ParameterizedTest
    @ValueSource(strings = ["contracts", "invoices", "flats", "tenants", "landlords"])
    fun `database error on creation does not get into the redirect URL`(type: String) {
        submit("/$type/create", invalidParameters(type), "/$type?error=create&errorMessage=")
    }

    @ParameterizedTest
    @ValueSource(strings = ["contracts", "invoices", "flats", "tenants", "landlords"])
    fun `database error on edit does not get into the redirect URL`(type: String) {
        val id = when (type) {
            "contracts" -> scenario.contract(scenario.flat("B", 40), scenario.tenant("M2"), 1).id
            "invoices" -> scenario.generalInvoice("Wasser", "100", SplitAlgorithmType.ByArea).id
            "flats" -> scenario.flat("B", 40).id
            "tenants" -> scenario.tenant("M2").id
            "landlords" -> scenario.landlord().id
            else -> error("unknown type $type")
        }

        submit("/$type/edit/$id", invalidParameters(type), "/$type/show/$id?error=edit&errorMessage=")
    }

    @Test
    fun `database error on deletion does not get into the redirect URL`() {
        val flat = scenario.flat("A", 60)
        val tenant = scenario.tenant("M1")
        val contract = scenario.contract(flat, tenant, 2)
        scenario.contractInvoice("Heizung", "100", contract)

        // all of them are still referenced, so the foreign keys prevent the deletion
        for (path in listOf("/flats" to flat.id, "/tenants" to tenant.id, "/contracts" to contract.id)) {
            val (type, id) = path
            submit("$type/delete/$id", emptyMap(), "$type/show/$id?error=delete&errorMessage=")
        }
    }

    private fun submit(url: String, parameters: Map<String, String>, expectedRedirect: String) {
        val request = post(url).with(csrf())
        parameters.forEach { (name, value) -> request.param(name, value) }
        mockMvc.perform(request).andExpect(redirectedUrl(expectedRedirect))
    }

    /** Valid for the application, but rejected by the database: texts longer than the column, or a date beyond the range of PostgreSQL. */
    private fun invalidParameters(type: String): Map<String, String> {
        val tooLong = "x".repeat(256)
        return when (type) {
            "contracts" -> mapOf(
                "flat" to scenario.flat("A", 60).id.toString(),
                "tenant" to scenario.tenant("M1").id.toString(),
                "persons" to "1",
                "start" to "2019-01-01",
                "end" to "+10000000-01-01",
            )

            "invoices" -> mapOf(
                "description" to tooLong,
                "price" to "10000",
                "type" to "General",
                "splitAlgorithm" to "ByArea",
                "order" to "0",
                "start" to "2019-01-01",
                "end" to "2019-12-31",
            )

            "flats" -> mapOf("name" to tooLong, "area" to "60", "order" to "0")

            "tenants" -> person(tooLong) + mapOf("gender" to "FEMALE", "formOfAddress" to "FORMAL")

            "landlords" -> person(tooLong) + mapOf("iban" to "DE02120300000000202051", "start" to "2019")

            else -> error("unknown type $type")
        }
    }

    private fun person(lastName: String) = mapOf(
        "firstName" to "Erika",
        "lastName" to lastName,
        "street" to "Hauptstrasse",
        "houseNumber" to "1",
        "zipCode" to "12345",
        "city" to "Musterstadt",
    )
}
