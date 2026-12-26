package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.ByAreaSplitAlgorithm
import de.cramer.nebenkosten.entities.ByPersonsSplitAlgorithm
import de.cramer.nebenkosten.entities.Contract
import de.cramer.nebenkosten.entities.ContractInvoice
import de.cramer.nebenkosten.entities.GeneralInvoice
import de.cramer.nebenkosten.entities.Invoice
import de.cramer.nebenkosten.entities.Invoice_
import de.cramer.nebenkosten.entities.LinearSplitAlgorithm
import de.cramer.nebenkosten.entities.LocalDatePeriod
import de.cramer.nebenkosten.entities.MonetaryAmount
import de.cramer.nebenkosten.entities.SimplePersonFallback
import de.cramer.nebenkosten.entities.SplitAlgorithm
import de.cramer.nebenkosten.entities.SplitAlgorithmType.ByArea
import de.cramer.nebenkosten.entities.SplitAlgorithmType.ByPersons
import de.cramer.nebenkosten.entities.SplitAlgorithmType.Linear
import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.exceptions.ConflictException
import de.cramer.nebenkosten.exceptions.NotFoundException
import de.cramer.nebenkosten.extensions.overlappingDatePeriodSpecification
import de.cramer.nebenkosten.forms.InvoiceForm
import de.cramer.nebenkosten.forms.InvoiceType
import de.cramer.nebenkosten.forms.InvoiceType.General
import de.cramer.nebenkosten.repositories.InvoiceRepository
import org.springframework.context.MessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import kotlin.jvm.optionals.getOrElse

@Service
class InvoiceService(
    private val repository: InvoiceRepository,
    private val contractService: ContractService,
    private val messageSource: MessageSource,
) {
    fun getInvoices(includeClosed: Boolean = false): List<Invoice> =
        (if (includeClosed) repository.findAll() else repository.findAll(overlappingDatePeriodSpecification(LocalDatePeriod(LocalDate.now()))))
            .sorted()

    fun getInvoicesByTimePeriod(period: LocalDatePeriod): List<Invoice> =
        repository.findAll(overlappingDatePeriodSpecification(period))
            .sorted()

    fun getInvoice(id: Long): Invoice =
        repository.findById(id)
            .getOrElse { throw NotFoundException() }

    // NotFoundException and ConflictException are checked exceptions, which would commit by default
    @Transactional(rollbackFor = [Exception::class])
    fun editInvoice(id: Long, form: InvoiceForm): Invoice {
        val existing = repository.findById(id).getOrElse { throw ConflictException() }
        val typeChanged = existing.type() != form.type
        // Build the replacement before deleting so that validation errors do not lose the old invoice.
        val replacement = form.toInvoice(if (typeChanged) 0 else id)
        if (typeChanged) {
            repository.delete(existing)
        }
        return repository.save(replacement)
    }

    fun createInvoice(form: InvoiceForm): Invoice =
        repository.save(form.toInvoice(0))

    fun deleteInvoice(id: Long) {
        if (repository.existsById(id)) {
            repository.deleteById(id)
        } else {
            throw NotFoundException()
        }
    }

    private fun Invoice.type() = if (this is GeneralInvoice) General else InvoiceType.Contract

    private fun InvoiceForm.toInvoice(id: Long) = when (type) {
        General -> GeneralInvoice(
            id = id,
            description = description,
            period = LocalDatePeriod(start, end),
            price = monetaryAmount,
            order = order,
            splitAlgorithm = toSplitAlgorithm(),
        )
        InvoiceType.Contract -> ContractInvoice(
            id = id,
            description = description,
            period = LocalDatePeriod(start, end),
            price = monetaryAmount,
            order = order,
            contract = toContract(),
        )
    }

    private fun InvoiceForm.toSplitAlgorithm(): SplitAlgorithm = when (splitAlgorithmType) {
        ByArea -> ByAreaSplitAlgorithm
        ByPersons -> ByPersonsSplitAlgorithm(SimplePersonFallback(0))
        Linear -> LinearSplitAlgorithm
        else -> throw BadRequestException()
    }

    private fun InvoiceForm.toContract(): Contract {
        val contract = contract?.let { contractService.getContract(it) } ?: throw BadRequestException()
        // an invoice that does not touch its contract could not be charged to anybody
        if (!contract.period.isOverlapping(LocalDatePeriod(start, end))) {
            throw BadRequestException(messageSource.getMessage("error.invoice.outsideOfContract", null, LocaleContextHolder.getLocale()))
        }
        return contract
    }

    private val InvoiceForm.monetaryAmount: MonetaryAmount
        @Suppress("MagicNumber")
        get() = MonetaryAmount(priceInCent) / 100

    private fun overlappingDatePeriodSpecification(period: LocalDatePeriod): Specification<Invoice> = overlappingDatePeriodSpecification(period) { it.get(Invoice_.period) }
}
