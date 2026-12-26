package de.cramer.nebenkosten.entities

import de.cramer.nebenkosten.testsupport.assertMoney
import de.cramer.nebenkosten.testsupport.billingPeriod
import de.cramer.nebenkosten.testsupport.contract
import de.cramer.nebenkosten.testsupport.flat
import de.cramer.nebenkosten.testsupport.generalInvoice
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.tenant
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PersonFallbackTest {

    private val flatA = flat(1, "A", 60)
    private val flatB = flat(2, "B", 40)
    private val tenant1 = tenant(1, "M1")
    private val tenant2 = tenant(2, "M2")

    private val fullYearA = billingPeriod(contract(flatA, tenant1, 2, year2019()))
    private val halfYearB = billingPeriod(contract(flatB, tenant2, 1, period("2019-01-01", "2019-06-30")))
    private val invoice = generalInvoice("300", LinearSplitAlgorithm)

    @Test
    fun `fallback counts one person for each unoccupied month`() {
        val result = SimplePersonFallback(1).getTotalFallbackTime(invoice, listOf(fullYearA, halfYearB))

        assertThat(result.toDouble()).isEqualTo(6.0)
    }

    @Test
    fun `fallback multiplies by the number of persons`() {
        val result = SimplePersonFallback(2).getTotalFallbackTime(invoice, listOf(fullYearA, halfYearB))

        assertThat(result.toDouble()).isEqualTo(12.0)
    }

    @Test
    fun `fallback discards a negative difference`() {
        // 7 + 6 months = 13 months in a 12 month invoice
        val first = billingPeriod(contract(flatA, tenant1, 1, period("2019-01-01", "2019-07-31")))
        val second = billingPeriod(contract(flatA, tenant2, 1, period("2019-07-01", "2019-12-31")))

        val result = SimplePersonFallback(1).getTotalFallbackTime(invoice, listOf(first, second))

        assertThat(result.toDouble()).isEqualTo(0.0)
    }

    @Test
    fun `by persons includes the fallback in the total`() {
        // 24 + 6 + 6 fallback = 36 person months
        val algorithm = ByPersonsSplitAlgorithm(SimplePersonFallback(1))

        val (a, b) = algorithm.split(generalInvoice("300", algorithm), listOf(fullYearA, halfYearB))

        assertMoney(a.splittedAmount, "200")
        assertMoney(b.splittedAmount, "50")
    }
}
