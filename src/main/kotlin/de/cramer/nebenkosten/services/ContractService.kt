package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.Contract
import de.cramer.nebenkosten.entities.Contract_
import de.cramer.nebenkosten.entities.Flat
import de.cramer.nebenkosten.entities.LocalDatePeriod
import de.cramer.nebenkosten.exceptions.ConflictException
import de.cramer.nebenkosten.exceptions.NotFoundException
import de.cramer.nebenkosten.forms.ContractForm
import de.cramer.nebenkosten.repositories.ContractRepository
import de.cramer.nebenkosten.repositories.InvoiceRepository
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import java.time.LocalDate
import kotlin.jvm.optionals.getOrElse

@Service
class ContractService(
    private val repository: ContractRepository,
    private val flatService: FlatService,
    private val tenantService: TenantService,
    private val invoiceRepository: InvoiceRepository,
) {
    fun getContracts(includeClosed: Boolean = false): List<Contract> =
        (if (includeClosed) repository.findAll() else repository.findAll(overlappingDatePeriodSpecification(LocalDatePeriod(LocalDate.now()))))
            .sorted()

    fun getContract(id: Long): Contract = repository.findById(id)
        .getOrElse { throw NotFoundException() }

    fun editContract(id: Long, form: ContractForm): Contract {
        if (!repository.existsById(id)) {
            throw ConflictException()
        }

        val contract = form.toContract().copy(id = id)
        requireFlatIsAvailable(contract)
        if (invoiceRepository.findAllByContractId(id).any { !it.period.isOverlapping(contract.period) }) {
            throw ConflictException("error.contract.invoiceOutsideOfContract")
        }
        return repository.save(contract)
    }

    fun createContract(form: ContractForm): Contract {
        val contract = form.toContract()
        requireFlatIsAvailable(contract)
        return repository.save(contract)
    }

    private fun requireFlatIsAvailable(contract: Contract) {
        if (getContractsByFlatAndPeriod(contract.flat, contract.period).any { it.id != contract.id }) {
            throw ConflictException("error.contract.flatAlreadyInUse")
        }
    }

    fun getContractsByPeriod(period: LocalDatePeriod): List<Contract> =
        repository.findAll(overlappingDatePeriodSpecification(period))

    fun getContractsByFlatAndPeriod(flat: Flat, period: LocalDatePeriod): List<Contract> =
        repository.findAll(
            overlappingDatePeriodSpecification(period).and { root, _, criteriaBuilder ->
                criteriaBuilder.equal(root.get(Contract_.flat), flat)
            },
        )

    fun deleteContract(id: Long) {
        if (repository.existsById(id)) {
            repository.deleteById(id)
        } else {
            throw NotFoundException()
        }
    }

    fun ContractForm.toContract() = Contract(
        flat = flatService.getFlat(flatId),
        tenant = tenantService.getTenant(tenantId),
        period = LocalDatePeriod(start, end),
        persons = persons,
    )

    private fun overlappingDatePeriodSpecification(period: LocalDatePeriod): Specification<Contract> = de.cramer.nebenkosten.extensions.overlappingDatePeriodSpecification(period) { it.get(Contract_.period) }
}
