package de.cramer.nebenkosten.testsupport

import de.cramer.nebenkosten.TestcontainersConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional

// FakeOidcProvider replaces the client, but Spring Boot still requires the id of the one in application.yml
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest(properties = ["spring.security.oauth2.client.registration.keycloak.client-id=mietnebenkosten"])
@Import(TestcontainersConfiguration::class, FakeOidcProvider::class)
@AutoConfigureMockMvc
@Transactional
annotation class IntegrationTest
