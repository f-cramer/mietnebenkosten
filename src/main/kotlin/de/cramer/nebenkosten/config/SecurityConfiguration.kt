package de.cramer.nebenkosten.config

import de.cramer.nebenkosten.security.AppOidcUserService
import de.cramer.nebenkosten.security.OidcLoginFailureHandler
import de.cramer.nebenkosten.services.UserService
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher

@Configuration
class SecurityConfiguration(
    private val userService: UserService,
) {

    @Bean
    fun configure(http: HttpSecurity): SecurityFilterChain = http
        .httpBasic {
            it.disable()
        }
        .authorizeHttpRequests {
            it.requestMatchers(
                PathPatternRequestMatcher.withDefaults().matcher("/css/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/js/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/webjars/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/favicon.svg"),
                PathPatternRequestMatcher.withDefaults().matcher("/login"),
                EndpointRequest.toAnyEndpoint(),
            ).permitAll()
            it.anyRequest().authenticated()
        }
        .oauth2Login {
            it.loginPage("/login")
            it.failureHandler(OidcLoginFailureHandler())
            it.userInfoEndpoint { endpoint -> endpoint.oidcUserService(AppOidcUserService(userService)) }
        }
        .build()
}
