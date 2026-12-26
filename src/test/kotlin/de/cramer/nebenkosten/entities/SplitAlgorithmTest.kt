package de.cramer.nebenkosten.entities

import de.cramer.nebenkosten.testsupport.assertMoney
import de.cramer.nebenkosten.testsupport.billingPeriod
import de.cramer.nebenkosten.testsupport.contract
import de.cramer.nebenkosten.testsupport.fixedClock
import de.cramer.nebenkosten.testsupport.flat
import de.cramer.nebenkosten.testsupport.generalInvoice
import de.cramer.nebenkosten.testsupport.period
import de.cramer.nebenkosten.testsupport.tenant
import de.cramer.nebenkosten.testsupport.year2019
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class SplitAlgorithmTest {

    private val flatA = flat(1, "A", 60)
    private val flatB = flat(2, "B", 40)
    private val tenant1 = tenant(1, "M1")
    private val tenant2 = tenant(2, "M2")
    private val tenant3 = tenant(3, "M3")

    private val contractA = contract(flatA, tenant1, 2, year2019())
    private val contractB = contract(flatB, tenant2, 1, year2019())
    private val periodA = billingPeriod(contractA)
    private val periodB = billingPeriod(contractB)

    private fun bd(value: String) = BigDecimal(value)

    private fun assertValue(actual: BigDecimal?, expected: String) {
        assertThat(actual).isNotNull
        assertThat(actual!!.toDouble()).isEqualTo(expected.toDouble(), within(0.000001))
    }

    @Test
    fun `by area splits by flat area`() {
        val invoice = generalInvoice("1000", ByAreaSplitAlgorithm)

        val (a, b) = ByAreaSplitAlgorithm.split(invoice, listOf(periodA, periodB))

        assertMoney(a.splittedAmount, "600")
        assertMoney(b.splittedAmount, "400")
        assertValue(a.totalValue, "100")
        assertValue(a.splittedValue, "60")
        assertValue(b.splittedValue, "40")
    }

    @Test
    fun `by area splits a flat between two tenants by time`() {
        val invoice = generalInvoice("1000", ByAreaSplitAlgorithm)
        val m2 = billingPeriod(contract(flatB, tenant2, 1, period("2019-01-01", "2019-06-30")))
        val m3 = billingPeriod(contract(flatB, tenant3, 1, period("2019-07-01", "2019-12-31")))

        val (a, b2, b3) = ByAreaSplitAlgorithm.split(invoice, listOf(periodA, m2, m3))

        assertMoney(a.splittedAmount, "600")
        assertMoney(b2.splittedAmount, "200")
        assertMoney(b3.splittedAmount, "200")
    }

    @Test
    fun `by area weights partial months by days of the month`() {
        // invoice length 3 months; M2 = 1 + 14/28 = 1.5, M3 = 14/28 + 1 = 1.5
        // each 1.5 / 3 * 40 / 100 * 1000 = 200
        val invoice = generalInvoice("1000", ByAreaSplitAlgorithm, period("2019-01-01", "2019-03-31"))
        val a = billingPeriod(contractA, period("2019-01-01", "2019-03-31"))
        val m2 = billingPeriod(contract(flatB, tenant2, 1, period("2019-01-01", "2019-02-14")))
        val m3 = billingPeriod(contract(flatB, tenant3, 1, period("2019-02-15", "2019-12-31")), period("2019-02-15", "2019-03-31"))

        val result = ByAreaSplitAlgorithm.split(invoice, listOf(a, m2, m3))

        assertMoney(result[0].splittedAmount, "600")
        assertMoney(result[1].splittedAmount, "200")
        assertMoney(result[2].splittedAmount, "200")
    }

    @Test
    fun `linear uses only the part of the invoice inside the billing year`() {
        // invoice 2018-07-01..2019-06-30 (12 months), billing periods cut to 2019 (6 months)
        // each 6/12 * 1/2 * 1200 = 300
        val invoice = generalInvoice("1200", LinearSplitAlgorithm, period("2018-07-01", "2019-06-30"))

        val result = LinearSplitAlgorithm.split(invoice, listOf(billingPeriod(contractA, year2019()), billingPeriod(contractB, year2019())))

        assertMoney(result[0].splittedAmount, "300")
        assertMoney(result[1].splittedAmount, "300")
    }

    @Test
    fun `linear splits equally between flats`() {
        val invoice = generalInvoice("100", LinearSplitAlgorithm)

        val (a, b) = LinearSplitAlgorithm.split(invoice, listOf(periodA, periodB))

        assertMoney(a.splittedAmount, "50")
        assertMoney(b.splittedAmount, "50")
        assertValue(a.totalValue, "2")
    }

    @Test
    fun `billing period outside of the invoice period gets nothing`() {
        val invoice = generalInvoice("1000", ByAreaSplitAlgorithm)
        val old = billingPeriod(contract(flatB, tenant2, 1, period("2018-01-01", "2018-12-31")))

        val (a, b) = ByAreaSplitAlgorithm.split(invoice, listOf(periodA, old))

        assertValue(b.splittedValue, "0")
        assertMoney(b.splittedAmount, "0")
        assertMoney(a.splittedAmount, "600")
    }

    @Test
    fun `by persons splits by person months`() {
        val algorithm = ByPersonsSplitAlgorithm(SimplePersonFallback(0))
        val invoice = generalInvoice("300", algorithm)

        val (a, b) = algorithm.split(invoice, listOf(periodA, periodB))

        assertMoney(a.splittedAmount, "200")
        assertMoney(b.splittedAmount, "100")
        assertValue(a.totalValue, "36")
        assertValue(a.splittedValue, "24")
        assertValue(b.splittedValue, "12")
    }

    @Test
    fun `by persons weights partial months by days of the month`() {
        // M2 = 6 + 16/31 person months, M3 = 5 + 15/31, together 12 -> total 24 + 12 = 36
        val algorithm = ByPersonsSplitAlgorithm(SimplePersonFallback(0))
        val invoice = generalInvoice("300", algorithm)
        val m2 = billingPeriod(contract(flatB, tenant2, 1, period("2019-01-01", "2019-07-16")))
        val m3 = billingPeriod(contract(flatB, tenant3, 1, period("2019-07-17", "2019-12-31")))

        val (a, b2, b3) = algorithm.split(invoice, listOf(periodA, m2, m3))

        assertValue(a.totalValue, "36")
        assertMoney(a.splittedAmount, "200")
        assertMoney(b2.splittedAmount, (300 * (6 + 16.0 / 31) / 36).toString())
        assertMoney(b3.splittedAmount, (300 * (5 + 15.0 / 31) / 36).toString())
    }

    @Test
    fun `merging values`() {
        assertValue(ByAreaSplitAlgorithm.mergeValues(listOf(bd("60"), bd("60"))), "60")
        val byPersons = ByPersonsSplitAlgorithm(SimplePersonFallback(0))
        assertValue(byPersons.mergeValues(listOf(bd("12"), bd("6"))), "18")
        assertThat(byPersons.mergeValues(emptyList())).isNull()
        assertValue(LinearSplitAlgorithm.mergeValues(listOf(bd("1"))), "1")
    }

    @Test
    fun `open ended invoice ends today`() {
        // invoice 2019-01-01..2020-12-31 = 24 months, billing periods 2019 = 12 months
        // each 12/24 * 1/2 * 120 = 30
        val invoice = generalInvoice("120", LinearSplitAlgorithm, period("2019-01-01", null))

        val result = LinearSplitAlgorithm.split(invoice, listOf(periodA, periodB), fixedClock("2020-12-31"))

        assertMoney(result[0].splittedAmount, "30")
        assertMoney(result[1].splittedAmount, "30")
    }

    private fun vacancy(id: Long, flat: Flat, period: LocalDatePeriod) =
        contract(flat, Tenant(id, "Leerstand", flat.name, Address.EMPTY, Gender.MALE, FormOfAddress.FORMAL, true, generated = true), 0, period)

    private val byPersons = ByPersonsSplitAlgorithm(SimplePersonFallback(0))

    @Test
    fun `by persons books on vacancies when nobody lives in the flats`() {
        val invoice = generalInvoice("300", byPersons)
        val a = billingPeriod(vacancy(10, flatA, year2019()))
        val b = billingPeriod(vacancy(11, flatB, year2019()))

        val (ra, rb) = byPersons.split(invoice, listOf(a, b))

        assertMoney(ra.splittedAmount, "150")
        assertMoney(rb.splittedAmount, "150")
        assertValue(ra.totalValue, "0")
        assertValue(ra.splittedValue, "0")
    }

    @Test
    fun `by persons books on the vacancy and not on contracts without persons`() {
        val invoice = generalInvoice("300", byPersons)
        val a = billingPeriod(contract(flatA, tenant1, 0, year2019()))
        val b = billingPeriod(vacancy(10, flatB, year2019()))

        val (ra, rb) = byPersons.split(invoice, listOf(a, b))

        assertMoney(ra.splittedAmount, "0")
        assertMoney(rb.splittedAmount, "300")
    }

    @Test
    fun `by persons does not crash if nobody lives in the flats`() {
        val invoice = generalInvoice("300", byPersons)
        val empty = billingPeriod(contract(flatA, tenant1, 0, year2019()))

        val result = byPersons.split(invoice, listOf(empty))

        assertThat(result).hasSize(1)
        assertMoney(result[0].splittedAmount, "300")
    }

    @Test
    fun `by persons weights vacancies by months`() {
        // weights: vacancy A 6 months, vacancy B 12 months, contract without persons ignored
        // A = 300 * 6 / 18 = 100, B = 300 * 12 / 18 = 200
        val invoice = generalInvoice("300", byPersons)
        val vacancyA = billingPeriod(vacancy(10, flatA, period("2019-01-01", "2019-06-30")))
        val emptyA = billingPeriod(contract(flatA, tenant1, 0, period("2019-07-01", "2019-12-31")))
        val vacancyB = billingPeriod(vacancy(11, flatB, year2019()))

        val (ra, ca, rb) = byPersons.split(invoice, listOf(vacancyA, emptyA, vacancyB))

        assertMoney(ra.splittedAmount, "100")
        assertMoney(ca.splittedAmount, "0")
        assertMoney(rb.splittedAmount, "200")
    }

    @Test
    fun `by persons gives nothing to a billing period outside of the invoice period`() {
        // person months within Jan-Jun: M1 2 * 6 = 12, M2 6, M3 0 -> 300 * 12/18 = 200, 300 * 6/18 = 100
        val invoice = generalInvoice("300", byPersons, period("2019-01-01", "2019-06-30"))
        val m2 = billingPeriod(contract(flatB, tenant2, 1, period("2019-01-01", "2019-06-30")))
        val m3 = billingPeriod(contract(flatB, tenant3, 1, period("2019-07-01", "2019-12-31")))

        val (a, b2, b3) = byPersons.split(invoice, listOf(periodA, m2, m3))

        assertValue(a.totalValue, "18")
        assertMoney(a.splittedAmount, "200")
        assertMoney(b2.splittedAmount, "100")
        assertValue(b3.splittedValue, "0")
        assertMoney(b3.splittedAmount, "0")
    }

    @Test
    fun `by persons uses only the part of the invoice inside the billing year`() {
        // invoice 2018-07-01..2019-06-30 (12 months), billing periods cut to 2019 (6 months): 1200 * 6/12 = 600
        // person months M1 12, M2 6 -> 600 * 12/18 = 400, 600 * 6/18 = 200
        val invoice = generalInvoice("1200", byPersons, period("2018-07-01", "2019-06-30"))

        val (a, b) = byPersons.split(invoice, listOf(periodA, periodB))

        assertMoney(a.splittedAmount, "400")
        assertMoney(b.splittedAmount, "200")
    }

    @Test
    fun `by persons ignores vacancies outside of the invoice period`() {
        // the only vacancy (Jan-Jun) does not overlap the invoice (Jul-Dec), so the contract without persons bears everything
        val invoice = generalInvoice("300", byPersons, period("2019-07-01", "2019-12-31"))
        val vacancyA = billingPeriod(vacancy(10, flatA, period("2019-01-01", "2019-06-30")))
        val emptyA = billingPeriod(contract(flatA, tenant1, 0, period("2019-07-01", "2019-12-31")))

        val (ra, ca) = byPersons.split(invoice, listOf(vacancyA, emptyA))

        assertMoney(ra.splittedAmount, "0")
        assertMoney(ca.splittedAmount, "300")
    }

    @Test
    fun `by persons returns nothing without billing periods`() {
        assertThat(byPersons.split(generalInvoice("300", byPersons), emptyList())).isEmpty()
    }
}
