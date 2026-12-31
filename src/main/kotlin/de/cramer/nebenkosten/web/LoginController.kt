package de.cramer.nebenkosten.web

import de.cramer.nebenkosten.extensions.set
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.servlet.support.ServletUriComponentsBuilder
import org.springframework.web.util.UriComponentsBuilder

@Controller
@RequestMapping("login")
class LoginController(
    private val clientRegistrations: ClientRegistrationRepository,
) {

    /** Forwards to Keycloak, except after an error: Keycloak would log in a rejected account again immediately. */
    @GetMapping
    fun login(
        model: Model,
        request: HttpServletRequest,
    ): String {
        if ("error" !in request.parameterMap) return "redirect:/oauth2/authorization/$REGISTRATION_ID"

        model["logoutUri"] = logoutUri(ServletUriComponentsBuilder.fromContextPath(request).path("/login").toUriString())
        return "login"
    }

    /** Ends the session at Keycloak, to use another account. `null` if the provider has no endpoint for it. */
    private fun logoutUri(postLogoutRedirectUri: String): String? {
        val registration = clientRegistrations.findByRegistrationId(REGISTRATION_ID)
        val endSessionEndpoint = registration?.providerDetails?.configurationMetadata?.get("end_session_endpoint") as? String ?: return null
        return UriComponentsBuilder.fromUriString(endSessionEndpoint)
            .queryParam("client_id", "{clientId}")
            .queryParam("post_logout_redirect_uri", "{redirectUri}")
            .encode()
            .buildAndExpand(registration.clientId, postLogoutRedirectUri)
            .toUriString()
    }

    private companion object {
        const val REGISTRATION_ID = "keycloak"
    }
}
