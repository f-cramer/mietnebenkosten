package de.cramer.nebenkosten

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestcontainersConfiguration::class)
class MietnebenkostenApplicationTests {

    @Test
    @Suppress("EmptyFunctionBlock")
    fun contextLoads() {
    }
}
