package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.forms.LandlordForm
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Year
import java.util.Locale

@IntegrationTest
@WithMockUser
class LandlordListTest @Autowired constructor(
    private val mockMvc: MockMvc,
    private val landlordService: LandlordService,
) {

    @Test
    fun `list tells landlords with the same name apart by their period`() {
        createLandlord(2015, 2018)
        createLandlord(2019, 2019)
        createLandlord(2020, null)

        val html = mockMvc.perform(get("/landlords").locale(Locale.GERMANY)).andExpect(status().isOk).andReturn().response.contentAsString

        assertThat(html.replace(TAG, "").replace(WHITESPACE, " "))
            .contains("Monika Beispiel (2015 bis 2018) Monika Beispiel (2019) Monika Beispiel (seit 2020)")
    }

    private fun createLandlord(start: Int, end: Int?) {
        landlordService.createLandlord(
            LandlordForm("Monika", "Beispiel", "Teststraße", 1, "12345", "Teststadt", null, "DE00", Year.of(start), end?.let { Year.of(it) }),
        )
    }

    private companion object {
        private val TAG = Regex("<[^>]*>")
        private val WHITESPACE = Regex("\\s+")
    }
}
