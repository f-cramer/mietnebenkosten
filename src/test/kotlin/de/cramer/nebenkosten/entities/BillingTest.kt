package de.cramer.nebenkosten.entities

import de.cramer.nebenkosten.testsupport.assertMoney
import de.cramer.nebenkosten.testsupport.generalInvoice
import de.cramer.nebenkosten.testsupport.landlord
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.tenant
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.RoundingMode

class BillingTest {

    private val tenant = tenant(1, "Mustermann")

    private fun entry(price: String, description: String = "Rechnung"): BillingEntry {
        val amount = MonetaryAmount(BigDecimal(price))
        return BillingEntry(generalInvoice(price, LinearSplitAlgorithm, description = description), null, null, amount)
    }

    private fun billing(periods: List<LocalDatePeriod>, entries: List<BillingEntry> = emptyList()) =
        Billing(landlord(), tenant, periods, entries)

    @Test
    fun `total sums the proportional prices of all entries`() {
        val billing = billing(listOf(year2019()), listOf(entry("10"), entry("20.50")))

        assertMoney(billing.total, "30.50")
    }

    @Test
    fun `total of a billing without entries is zero`() {
        assertMoney(billing(listOf(year2019())).total, "0")
    }

    @Test
    fun `rounding up rounds every entry and the total`() {
        val rounded = billing(listOf(year2019()), listOf(entry("333.333333"))).round(2, RoundingMode.UP)

        assertThat(rounded.entries.single().proportionalPrice.amount).isEqualByComparingTo("333.34")
        assertThat(rounded.total.amount).isEqualByComparingTo("333.34")
    }

    @Test
    fun `billings of the same tenant with identical periods compare as equal`() {
        val a = billing(listOf(year2019()))
        val b = billing(listOf(year2019()))

        assertThat(a.compareTo(b)).isZero()
    }

    @Test
    fun `a billing whose periods are a prefix of the other's sorts first`() {
        val short = billing(listOf(period("2019-01-01", "2019-03-31")))
        val long = billing(listOf(period("2019-01-01", "2019-03-31"), period("2019-07-01", "2019-12-31")))

        assertThat(short.compareTo(long)).isNegative()
    }
}
