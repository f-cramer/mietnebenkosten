package de.cramer.nebenkosten.entities

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import de.cramer.nebenkosten.extensions.getLengthInMonths
import de.cramer.nebenkosten.extensions.toInternalBigDecimal
import java.math.BigDecimal
import java.time.Clock

@JsonTypeInfo(use = JsonTypeInfo.Id.MINIMAL_CLASS, include = JsonTypeInfo.As.PROPERTY)
@JsonSubTypes(JsonSubTypes.Type(SimplePersonFallback::class))
sealed class PersonFallback {

    abstract fun getTotalFallbackTime(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock = Clock.systemDefaultZone()): BigDecimal
}

data class SimplePersonFallback(
    private val persons: Int = 1,
) : PersonFallback() {

    override fun getTotalFallbackTime(invoice: Invoice, billingPeriods: Collection<BillingPeriod>, clock: Clock): BigDecimal {
        val totalLengthInMonths = invoice.period.getLengthInMonths(clock)
        return (
            persons * billingPeriods
                .groupBy { it.contract.flat }
                .values
                .asSequence()
                .map { b -> totalLengthInMonths - b.sumOf { it.period.getLengthInMonths(clock) } }
                .filter { it > 0 }
                .sum()
            ).toInternalBigDecimal()
    }
}
