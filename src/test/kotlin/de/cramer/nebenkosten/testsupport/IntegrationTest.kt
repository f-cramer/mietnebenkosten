package de.cramer.nebenkosten.testsupport

import de.cramer.nebenkosten.TestcontainersConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest
@Import(TestcontainersConfiguration::class, FakeOidcProvider::class)
@AutoConfigureMockMvc
@Transactional
annotation class IntegrationTest
