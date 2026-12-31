package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.entities.User
import de.cramer.nebenkosten.services.UserService
import de.cramer.nebenkosten.testsupport.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin
import org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated
import org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.web.util.UriComponentsBuilder
import java.net.URLDecoder

@IntegrationTest
@ExtendWith(OutputCaptureExtension::class)
class OidcLoginTest @Autowired constructor(
    private val mockMvc: MockMvc,
    private val userService: UserService,
) {

    @Test
    fun `login page forwards to keycloak`() {
        mockMvc.perform(get("/login")).andExpect(redirectedUrl("/oauth2/authorization/keycloak"))
    }

    @Test
    fun `login of a known user leads to the requested page`() {
        userService.saveUser(User("erika"))
        val session = MockHttpSession()
        mockMvc.perform(get("/tenants").session(session)).andExpect(redirectedUrl("/login"))
        login("sub-1", "ERIKA", session)
            .andExpect(authenticated().withUsername("erika"))
            .andExpect(redirectedUrlPattern("**/tenants?continue"))
        assertEquals("sub-1", userService.getUser("erika")?.oidcSubject)
    }

    @Test
    fun `settings are shown after the login`() {
        userService.saveUser(User("erika"))
        val session = MockHttpSession()
        login("sub-1", "erika", session)
        mockMvc.perform(get("/tenants").session(session)).andExpect(content().string(containsString("settings-dialog")))
    }

    @Test
    fun `account without a user is rejected and the reason is logged`(output: CapturedOutput) {
        login("sub-1", "unknown").andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated())
        assertTrue("unknown_account" in output.out)
    }

    @Test
    fun `error page offers another login and the logout at keycloak`() {
        mockMvc.perform(get("/login?error"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("href=\"/login\"")))
            .andExpect(
                content().string(
                    containsString(
                        "https://sso.example/realms/home/protocol/openid-connect/logout" +
                            "?client_id=mietnebenkosten&amp;post_logout_redirect_uri=http%3A%2F%2Flocalhost%2Flogin",
                    ),
                ),
            )
            .andExpect(content().string(not(containsString("name=\"password\""))))
    }

    @Test
    fun `cancelled login shows the error page`(output: CapturedOutput) {
        cancelLogin().andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated())
        assertTrue("access_denied" in output.out)
        assertFalse("(null)" in output.out)
    }

    @Test
    fun `error parameters cannot forge log lines`(output: CapturedOutput) {
        val forged = "forged log line"
        cancelLogin("server_error", "broken\r\n$forged").andExpect(redirectedUrl("/login?error"))
        assertTrue(forged in output.out)
        assertThat(output.out.lines()).noneMatch { it.startsWith(forged) }
    }

    @Test
    fun `callback without a started login shows the error page`() {
        mockMvc.perform(get("/login/oauth2/code/keycloak").param("code", "x").param("state", "y"))
            .andExpect(redirectedUrl("/login?error"))
    }

    @Test
    fun `redirect uri uses the public address behind the proxy`() {
        val location = mockMvc.perform(
            get("/oauth2/authorization/keycloak")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "example.org")
                .header("X-Forwarded-Prefix", "/nebenkosten"),
        ).andReturn().response.redirectedUrl!!
        assertEquals("https://example.org/nebenkosten/login/oauth2/code/keycloak", queryParameter(location, "redirect_uri"))
    }

    @Test
    fun `login with a password is not possible`() {
        mockMvc.perform(formLogin().user("erika").password("x"))
            .andExpect(status().isMethodNotAllowed)
            .andExpect(unauthenticated())
    }

    @Test
    fun `application does not start without a provider`() {
        start("spring.security.oauth2.client.registration.keycloak.client-id=mietnebenkosten") {
            assertThat(it).hasFailed().failure.rootCause().hasMessageContaining("Provider ID must be specified for client registration 'keycloak'")
        }
    }

    @Test
    fun `application does not start without a client id`() {
        start("spring.security.oauth2.client.provider.keycloak.issuer-uri=https://sso.example/realms/home") {
            assertThat(it).hasFailed().failure.rootCause().hasMessageContaining("Client id of registration 'keycloak' must not be empty")
        }
    }

    /** Starts only the configuration of the login, with application.yml and the given [property]. */
    private fun start(property: String, assertions: (AssertableApplicationContext) -> Unit) {
        ApplicationContextRunner()
            .withInitializer(ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(OAuth2ClientAutoConfiguration::class.java))
            .withPropertyValues(property)
            .run { assertions(it) }
    }

    /** Logs in at the provider with the account [subject] and returns the response to the callback. */
    private fun login(subject: String, username: String, session: MockHttpSession = MockHttpSession()): ResultActions =
        callback(session, "code" to "$subject|$username")

    /** Like [login], but the provider answers with an error, by default because the login is cancelled. */
    private fun cancelLogin(error: String = "access_denied", description: String? = null): ResultActions {
        val parameters = listOfNotNull("error" to error, description?.let { "error_description" to it })
        return callback(MockHttpSession(), *parameters.toTypedArray())
    }

    private fun callback(session: MockHttpSession, vararg parameters: Pair<String, String>): ResultActions {
        val location = mockMvc.perform(get("/oauth2/authorization/keycloak").session(session)).andReturn().response.redirectedUrl!!
        val request = get("/login/oauth2/code/keycloak")
            .session(session)
            .param("state", queryParameter(location, "state"))
        parameters.forEach { (name, value) -> request.param(name, value) }
        return mockMvc.perform(request)
    }

    private fun queryParameter(uri: String, name: String): String =
        URLDecoder.decode(UriComponentsBuilder.fromUriString(uri).build().queryParams.getFirst(name)!!, Charsets.UTF_8)
}
