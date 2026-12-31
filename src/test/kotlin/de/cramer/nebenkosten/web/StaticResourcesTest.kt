package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.testsupport.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@IntegrationTest
class StaticResourcesTest @Autowired constructor(
    private val mockMvc: MockMvc,
) {

    @Test
    fun `login error page gets its icon, styles and scripts without a login`() {
        val resources = resourcesOf(mockMvc.perform(get("/login?error")).andReturn().response.contentAsString)

        assertThat(resources).anyMatch { it.endsWith("/bootstrap.min.css") }.anyMatch { it.endsWith("/bootstrap.bundle.min.js") }.contains("/js/theme.js", "/favicon.svg")
        resources.forEach { mockMvc.perform(get(it)).andExpect(status().isOk) }
    }

    @ParameterizedTest
    @ValueSource(strings = ["flats", "tenants", "landlords", "contracts", "invoices", "billings"])
    fun `pages load nothing from other servers`(page: String) {
        val html = mockMvc.perform(get("/$page").with(user("test"))).andExpect(status().isOk).andReturn().response.contentAsString

        assertThat(resourcesOf(html)).isNotEmpty.allMatch { it.startsWith("/") && !it.startsWith("//") }
    }

    /** The addresses of all icons, stylesheets and scripts. */
    private fun resourcesOf(html: String): List<String> = RESOURCE.findAll(html).map { it.groupValues[1] }.toList()

    private companion object {
        private val RESOURCE = Regex("""<(?:link|script)\b[^>]*\b(?:href|src)="([^"]*)"""")
    }
}
