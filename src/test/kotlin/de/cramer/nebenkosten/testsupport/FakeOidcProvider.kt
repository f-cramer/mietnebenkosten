package de.cramer.nebenkosten.testsupport

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository
import org.springframework.security.oauth2.core.AuthorizationGrantType
import org.springframework.security.oauth2.core.OAuth2AccessToken
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse
import org.springframework.security.oauth2.core.oidc.StandardClaimNames
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtDecoderFactory
import java.time.Instant

/**
 * Replaces Keycloak in the tests: the client from application.yml with a provider that is never contacted. The
 * authorization code `"<sub>|<username>"` determines the account that logs in.
 */
@TestConfiguration(proxyBeanMethods = false)
class FakeOidcProvider {

    // without a user info endpoint, which Spring Security would request via HTTP
    @Bean
    fun clientRegistrations() = InMemoryClientRegistrationRepository(
        ClientRegistration.withRegistrationId("keycloak")
            .clientId("mietnebenkosten")
            .clientSecret("secret")
            .clientName("Keycloak")
            .scope("openid", "profile")
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .issuerUri(REALM)
            .authorizationUri("$REALM/protocol/openid-connect/auth")
            .tokenUri("$REALM/protocol/openid-connect/token")
            .jwkSetUri("$REALM/protocol/openid-connect/certs")
            .providerConfigurationMetadata(mapOf("end_session_endpoint" to "$REALM/protocol/openid-connect/logout"))
            .build(),
    )

    @Bean
    fun accessTokenResponseClient() = OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> { request ->
        val exchange = request.authorizationExchange
        val nonce = exchange.authorizationRequest.additionalParameters[OidcParameterNames.NONCE]
        OAuth2AccessTokenResponse.withToken("access-token")
            .tokenType(OAuth2AccessToken.TokenType.BEARER)
            .expiresIn(TOKEN_SECONDS)
            .additionalParameters(mapOf(OidcParameterNames.ID_TOKEN to "${exchange.authorizationResponse.code}|$nonce"))
            .build()
    }

    @Bean
    fun idTokenDecoderFactory() = JwtDecoderFactory<ClientRegistration> { registration ->
        JwtDecoder { token ->
            val (subject, username, nonce) = token.split('|')
            Jwt.withTokenValue(token)
                .header("alg", "none")
                .issuer(REALM)
                .subject(subject)
                .audience(listOf(registration.clientId))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(TOKEN_SECONDS))
                .claim(StandardClaimNames.PREFERRED_USERNAME, username)
                .claim(OidcParameterNames.NONCE, nonce)
                .build()
        }
    }

    private companion object {
        const val REALM = "https://sso.example/realms/home"
        const val TOKEN_SECONDS = 300L
    }
}
