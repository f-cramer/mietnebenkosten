package de.cramer.nebenkosten.security

import de.cramer.nebenkosten.services.UserService
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.oidc.user.OidcUser

/** Loads the Keycloak account and rejects it if it does not belong to a user of the application. */
class AppOidcUserService(
    private val userService: UserService,
    private val delegate: OAuth2UserService<OidcUserRequest, OidcUser> = OidcUserService(),
) : OAuth2UserService<OidcUserRequest, OidcUser> {

    override fun loadUser(userRequest: OidcUserRequest): OidcUser {
        val account = delegate.loadUser(userRequest)
        val user = account?.subject?.let { userService.linkOidcAccount(it, account.preferredUsername) }
            ?: throw OAuth2AuthenticationException(
                OAuth2Error("unknown_account", "No user for subject ${account?.subject} (${account?.preferredUsername})", null),
            )
        return AppOidcUser(user.username, account.idToken, account.userInfo)
    }
}
