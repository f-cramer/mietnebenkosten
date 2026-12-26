package de.cramer.nebenkosten.testsupport

import de.cramer.nebenkosten.entities.Billing
import de.cramer.nebenkosten.entities.BillingEntry
import de.cramer.nebenkosten.entities.Contract
import de.cramer.nebenkosten.entities.Flat
import de.cramer.nebenkosten.entities.FormOfAddress
import de.cramer.nebenkosten.entities.Gender
import de.cramer.nebenkosten.entities.Invoice
import de.cramer.nebenkosten.entities.Landlord
import de.cramer.nebenkosten.entities.SplitAlgorithmType
import de.cramer.nebenkosten.entities.Tenant
import de.cramer.nebenkosten.forms.ContractForm
import de.cramer.nebenkosten.forms.FlatForm
import de.cramer.nebenkosten.forms.InvoiceForm
import de.cramer.nebenkosten.forms.InvoiceType
import de.cramer.nebenkosten.forms.LandlordForm
import de.cramer.nebenkosten.forms.TenantForm
import de.cramer.nebenkosten.services.ContractService
import de.cramer.nebenkosten.services.FlatService
import de.cramer.nebenkosten.services.InvoiceService
import de.cramer.nebenkosten.services.LandlordService
import de.cramer.nebenkosten.services.TenantService
import java.math.BigDecimal
import java.time.Year

class Scenario(
    private val flats: FlatService,
    private val tenants: TenantService,
    private val contracts: ContractService,
    private val invoices: InvoiceService,
    private val landlords: LandlordService,
) {

    fun landlord(start: Int = 2017, end: Int? = null): Landlord =
        landlords.createLandlord(
            LandlordForm("Test", "Vermieter", "Teststraße", 1, "12345", "Teststadt", null, "DE00 0000 0000 0000 0000 00", Year.of(start), end?.let { Year.of(it) }),
        )

    fun flat(name: String, area: Long, order: Int = 0): Flat =
        flats.createFlat(FlatForm(name, area, order))

    fun tenant(lastName: String): Tenant =
        tenants.createTenant(TenantForm("Test", lastName, "Teststraße", 1, "12345", "Teststadt", null, Gender.MALE, FormOfAddress.FORMAL, hidden = false))

    fun contract(flat: Flat, tenant: Tenant, persons: Int, start: String = "2019-01-01", end: String? = "2019-12-31"): Contract =
        contracts.createContract(ContractForm(flat.id, tenant.id, persons, date(start), end?.let(::date)))

    fun generalInvoice(description: String, euros: String, split: SplitAlgorithmType, start: String = "2019-01-01", end: String? = "2019-12-31"): Invoice =
        invoices.createInvoice(InvoiceForm(description, euros.toCents(), InvoiceType.General, split, null, 0, date(start), end?.let(::date)))

    fun contractInvoice(description: String, euros: String, contract: Contract, start: String = "2019-01-01", end: String? = "2019-12-31"): Invoice =
        invoices.createInvoice(InvoiceForm(description, euros.toCents(), InvoiceType.Contract, null, contract.id, 0, date(start), end?.let(::date)))

    private fun String.toCents(): Long = BigDecimal(this).movePointRight(2).longValueExact()
}

fun List<Billing>.of(tenant: Tenant): Billing = single { it.tenant.id == tenant.id }

fun List<Billing>.vacancy(flat: Flat): Billing = single { it.tenant.generated && it.tenant.lastName == flat.name }

fun Billing.entry(description: String): BillingEntry = entries.single { it.invoice.description == description }
