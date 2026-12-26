package de.cramer.nebenkosten.entities

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonSubTypes.Type
import com.fasterxml.jackson.annotation.JsonTypeInfo
import de.cramer.nebenkosten.extensions.getLengthInMonths
import de.cramer.nebenkosten.extensions.toInternalBigDecimal
import java.math.BigDecimal
import java.time.Clock

@JsonTypeInfo(use = JsonTypeInfo.Id.MINIMAL_CLASS, include = JsonTypeInfo.As.PROPERTY)
@JsonSubTypes(Type(ByAreaSplitAlgorithm::class), Type(ByPersonsSplitAlgorithm::class), Type(LinearSplitAlgorithm::class))
sealed class SplitAlgorithm(
    @JsonIgnore val type: SplitAlgorithmType,
    @JsonIgnore val unit: String,
) {

    abstract fun split(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock = Clock.systemDefaultZone()): List<InvoiceSplit>

    abstract fun mergeValues(values: Collection<BigDecimal>): BigDecimal?

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SplitAlgorithm

        if (type != other.type) return false
        if (unit != other.unit) return false

        return true
    }

    override fun hashCode(): Int {
        var result = type.hashCode()
        result = 31 * result + unit.hashCode()
        return result
    }
}

abstract class ByTimeSplitAlgorithm(type: SplitAlgorithmType, unit: String) : SplitAlgorithm(type, unit) {

    override fun split(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): List<InvoiceSplit> {
        val totalLength = invoice.period.getLengthInMonths(clock).toInternalBigDecimal()
        val total = getTotal(invoice, billingPeriods, clock)
        return billingPeriods
            .map {
                val (splittedValue, splittedPrice) = getNewPrice(invoice, totalLength, it, total, clock)
                InvoiceSplit(invoice, it, total, splittedValue, splittedPrice)
            }
    }

    protected abstract fun getPart(invoice: Invoice, billingPeriod: BillingPeriod, clock: Clock): BigDecimal

    protected abstract fun getTotal(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): BigDecimal

    protected open fun getNewPrice(invoice: Invoice, totalLength: BigDecimal, billingPeriod: BillingPeriod, total: BigDecimal, clock: Clock): Pair<BigDecimal, MonetaryAmount> =
        if (billingPeriod.period.isOverlapping(invoice.period)) {
            val billingPeriodLength = billingPeriod.period.intersect(invoice.period).getLengthInMonths(clock).toInternalBigDecimal()
            val part = getPart(invoice, billingPeriod, clock)
            val factor = billingPeriodLength / totalLength * part / total
            Pair(part, invoice.price * factor)
        } else {
            Pair(BigDecimal.ZERO, MonetaryAmount())
        }
}

object ByAreaSplitAlgorithm : ByTimeSplitAlgorithm(SplitAlgorithmType.ByArea, "m²") {

    override fun getPart(invoice: Invoice, billingPeriod: BillingPeriod, clock: Clock): BigDecimal = billingPeriod.contract.flat.area.toInternalBigDecimal()

    override fun getTotal(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): BigDecimal = billingPeriods.asSequence()
        .map { it.contract.flat }
        .distinct()
        .sumOf { it.area }
        .toInternalBigDecimal()

    override fun mergeValues(values: Collection<BigDecimal>): BigDecimal? =
        values.firstOrNull()
}

data class ByPersonsSplitAlgorithm(
    private val personFallback: PersonFallback,
) : SplitAlgorithm(SplitAlgorithmType.ByPersons, "PM") {

    override fun split(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): List<InvoiceSplit> {
        if (billingPeriods.isEmpty()) {
            return emptyList()
        }

        val price = getPriceInBillingSpan(invoice, billingPeriods, clock)
        val totalPersonMonths = getTotal(invoice, billingPeriods, clock)
        if (totalPersonMonths.signum() == 0) {
            return splitOnVacancies(invoice, price, billingPeriods, clock)
        }
        return billingPeriods
            .map {
                val part = getPart(invoice, it, clock)
                InvoiceSplit(invoice, it, totalPersonMonths, part, price * part / totalPersonMonths)
            }
    }

    /**
     * Only the part of the invoice that lies within the billed span is split, the rest belongs to the billings of other years.
     *
     * The billed span reaches from the earliest start to the latest end of all billing periods. This assumes that the billing periods
     * cover the whole billing year, which `BillingService` guarantees: every flat is completely covered by contracts and vacancies.
     */
    private fun getPriceInBillingSpan(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): MonetaryAmount {
        val periods = billingPeriods.map { it.period }
        val span = LocalDatePeriod(
            start = periods.minOf { it.start },
            end = if (periods.any { it.end == null }) null else periods.mapNotNull { it.end }.max(),
        )
        val monthsInSpan = getMonthsInInvoice(invoice, span, clock).toInternalBigDecimal()
        val invoiceMonths = invoice.period.getLengthInMonths(clock).toInternalBigDecimal()
        return invoice.price * (monthsInSpan / invoiceMonths)
    }

    /**
     * Nobody lives in the house during the invoice, so there are no person months to split by.
     * The [price] is booked on the vacancies (generated tenants) that overlap the invoice, weighted by months,
     * or on all overlapping billing periods if there are no such vacancies.
     */
    private fun splitOnVacancies(invoice: Invoice, price: MonetaryAmount, billingPeriods: Collection<BillingPeriod>, clock: Clock): List<InvoiceSplit> {
        val overlapping = billingPeriods.filter { it.period.isOverlapping(invoice.period) }
        val considered = overlapping.filter { it.contract.tenant.generated }.ifEmpty { overlapping }.toSet()
        val months = considered.associateWith { getMonthsInInvoice(invoice, it.period, clock).toInternalBigDecimal() }
        val totalMonths = months.values.sumOf { it }
        return billingPeriods.map {
            val amount = months[it]?.let { part -> price * part / totalMonths } ?: MonetaryAmount()
            InvoiceSplit(invoice, it, BigDecimal.ZERO, BigDecimal.ZERO, amount)
        }
    }

    private fun getMonthsInInvoice(invoice: Invoice, period: LocalDatePeriod, clock: Clock): Double =
        if (period.isOverlapping(invoice.period)) {
            period.intersect(invoice.period).getLengthInMonths(clock)
        } else {
            0.0
        }

    override fun mergeValues(values: Collection<BigDecimal>): BigDecimal? =
        if (values.isEmpty()) null else values.sumOf { it }

    private fun getPart(invoice: Invoice, billingPeriod: BillingPeriod, clock: Clock): BigDecimal =
        (billingPeriod.contract.persons * getMonthsInInvoice(invoice, billingPeriod.period, clock)).toInternalBigDecimal()

    private fun getTotal(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): BigDecimal {
        val simpleTotal = billingPeriods.sumOf { getPart(invoice, it, clock) }
        val additional = personFallback.getTotalFallbackTime(invoice, billingPeriods, clock)
        return simpleTotal + additional
    }
}

object LinearSplitAlgorithm : ByTimeSplitAlgorithm(SplitAlgorithmType.Linear, "") {

    override fun getPart(invoice: Invoice, billingPeriod: BillingPeriod, clock: Clock): BigDecimal = BigDecimal.ONE

    override fun getTotal(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): BigDecimal =
        billingPeriods.asSequence()
            .map { it.contract.flat }
            .distinct()
            .count()
            .toInternalBigDecimal()

    override fun mergeValues(values: Collection<BigDecimal>): BigDecimal? =
        values.firstOrNull()
}

enum class SplitAlgorithmType {
    ByArea,
    ByPersons,
    Linear,
}
