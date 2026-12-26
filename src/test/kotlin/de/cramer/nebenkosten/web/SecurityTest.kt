package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.testsupport.IntegrationTest
import org.hamcrest.Matchers.endsWith
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class SecurityTest @Autowired constructor(
    private val mockMvc: MockMvc,
) {

    @Test
    fun `anonymous access to a page redirects to login`() {
        mockMvc.perform(get("/flats"))
            .andExpect(status().is3xxRedirection)
            .andExpect(header().string("Location", endsWith("/login")))
    }

    @Test
    fun `static resources are public`() {
        mockMvc.perform(get("/css/root.css")).andExpect(status().isOk)
    }

    @Test
    fun `health endpoint is public`() {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk)
    }

    @Test
    fun `login page is public`() {
        mockMvc.perform(get("/login")).andExpect(status().isOk)
    }
}
