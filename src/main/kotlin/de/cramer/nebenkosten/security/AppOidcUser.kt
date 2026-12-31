package de.cramer.nebenkosten.security

import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.OidcUserInfo
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser

/** User logged in with Keycloak. [getName] is the username in the application, not the one of the Keycloak account. */
class AppOidcUser(
    private val username: String,
    idToken: OidcIdToken,
    userInfo: OidcUserInfo?,
) : DefaultOidcUser(emptyList(), idToken, userInfo) {
    override fun getName(): String = username

    companion object {
        private const val serialVersionUID: Long = 1L
    }
}
