package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.security.AppOidcUser
import de.cramer.nebenkosten.testsupport.IntegrationTest
import de.cramer.nebenkosten.testsupport.fixedClock
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.boot.info.BuildProperties
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.Locale
import java.util.Properties

@IntegrationTest
class AppVersionTest @Autowired constructor(
    private val mockMvc: MockMvc,
) {

    @ParameterizedTest
    @ValueSource(strings = ["flats", "tenants", "landlords", "contracts", "invoices", "billings"])
    fun `lists show build time and commit`(page: String) = assertShowsVersion("/$page")

    @ParameterizedTest
    @ValueSource(strings = ["flats", "tenants", "landlords", "contracts", "invoices"])
    fun `forms show build time and commit`(page: String) = assertShowsVersion("/$page/create")

    @Test
    fun `login error page does not show the version`() {
        mockMvc.perform(get("/login?error"))
            .andExpect(status().isOk)
            .andExpect(content().string(not(containsString("abc1234"))))
    }

    @Test
    fun `time is formatted in the time zone of the clock`() {
        val version = appVersion("commit" to "abc1234", "time" to "2026-11-08T16:05:00Z")

        assertThat(version.known).isTrue()
        assertThat(version.formatTime(Locale.GERMANY)).isEqualTo("08.11.2026, 16:05")
    }

    @Test
    fun `version is unknown without build information`() {
        val withoutFile = AppVersion(StaticListableBeanFactory().getBeanProvider(BuildProperties::class.java), fixedClock("2026-01-01"))

        assertThat(withoutFile.known).isFalse()
        assertThat(appVersion("time" to "2026-11-08T16:05:00Z").known).isFalse()
        assertThat(appVersion("commit" to "abc1234").known).isFalse()
    }

    private fun assertShowsVersion(path: String) {
        val oidcUser = AppOidcUser("test", OidcIdToken.withTokenValue("token").subject("sub").build(), null)

        mockMvc.perform(get(path).with(oidcLogin().oidcUser(oidcUser)).locale(Locale.GERMANY))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Stand: 08.11.2026, ")))
            .andExpect(content().string(containsString(" · abc1234</footer>")))
    }

    private fun appVersion(vararg values: Pair<String, String>): AppVersion {
        val properties = BuildProperties(Properties().apply { values.forEach { (key, value) -> setProperty(key, value) } })
        val beans = StaticListableBeanFactory(mapOf("buildProperties" to properties))
        return AppVersion(beans.getBeanProvider(BuildProperties::class.java), fixedClock("2026-01-01"))
    }
}
