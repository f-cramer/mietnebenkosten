package de.cramer.nebenkosten.testsupport

import de.cramer.nebenkosten.entities.Address
import de.cramer.nebenkosten.entities.BillingPeriod
import de.cramer.nebenkosten.entities.Contract
import de.cramer.nebenkosten.entities.Flat
import de.cramer.nebenkosten.entities.FormOfAddress
import de.cramer.nebenkosten.entities.Gender
import de.cramer.nebenkosten.entities.GeneralInvoice
import de.cramer.nebenkosten.entities.Landlord
import de.cramer.nebenkosten.entities.LocalDatePeriod
import de.cramer.nebenkosten.entities.MonetaryAmount
import de.cramer.nebenkosten.entities.SplitAlgorithm
import de.cramer.nebenkosten.entities.Tenant
import de.cramer.nebenkosten.entities.YearPeriod
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset

fun date(iso: String): LocalDate = LocalDate.parse(iso)

fun period(start: String, end: String?): LocalDatePeriod = LocalDatePeriod(date(start), end?.let(::date))

fun year2019(): LocalDatePeriod = period("2019-01-01", "2019-12-31")

fun flat(id: Long, name: String, area: Long): Flat = Flat(id, name, area)

fun tenant(id: Long, lastName: String): Tenant =
    Tenant(id, "Test", lastName, Address.EMPTY, Gender.MALE, FormOfAddress.FORMAL, hidden = false)

fun contract(flat: Flat, tenant: Tenant, persons: Int, period: LocalDatePeriod): Contract =
    Contract(flat, tenant, persons, period)

fun billingPeriod(contract: Contract, period: LocalDatePeriod = contract.period): BillingPeriod =
    BillingPeriod(contract, period)

fun generalInvoice(
    price: String,
    split: SplitAlgorithm,
    period: LocalDatePeriod = year2019(),
    description: String = "Rechnung",
): GeneralInvoice = GeneralInvoice(0, description, period, MonetaryAmount(BigDecimal(price)), 0, split)

fun landlord(start: Int = 2017, end: Int? = null): Landlord =
    Landlord(0, "Test", "Vermieter", "DE00 0000 0000 0000 0000 00", Address.EMPTY, YearPeriod(Year.of(start), end?.let { Year.of(it) }))

fun fixedClock(iso: String): Clock = Clock.fixed(Instant.parse("${iso}T00:00:00Z"), ZoneOffset.UTC)

fun assertMoney(actual: MonetaryAmount, expected: String) {
    assertThat(actual.amount).isCloseTo(BigDecimal(expected), within(BigDecimal("0.000001")))
}
