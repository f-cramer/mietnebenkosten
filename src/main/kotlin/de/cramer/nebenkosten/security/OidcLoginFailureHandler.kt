package de.cramer.nebenkosten.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler

/** Logs why the login failed, the error page itself does not show the reason. */
class OidcLoginFailureHandler : SimpleUrlAuthenticationFailureHandler("/login?error") {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun onAuthenticationFailure(request: HttpServletRequest, response: HttpServletResponse, exception: AuthenticationException) {
        if (exception is OAuth2AuthenticationException) {
            val errorCode = exception.error.errorCode.withoutControlCharacters()
            val description = exception.error.description?.withoutControlCharacters()
            log.warn("login with Keycloak failed: {}{}", errorCode, description?.let { " ($it)" }.orEmpty())
        } else {
            log.warn("login with Keycloak failed", exception)
        }
        super.onAuthenticationFailure(request, response, exception)
    }

    // for an error callback both values come from request parameters, which must not be able to start new log lines
    private fun String.withoutControlCharacters(): String = replace(controlCharacters, " ")

    private companion object {
        // including the Unicode line and paragraph separators
        val controlCharacters = Regex("""[\p{Cc}\p{Zl}\p{Zp}]""")
    }
}
