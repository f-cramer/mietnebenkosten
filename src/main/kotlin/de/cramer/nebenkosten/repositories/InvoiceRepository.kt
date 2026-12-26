package de.cramer.nebenkosten.repositories

import de.cramer.nebenkosten.entities.ContractInvoice
import de.cramer.nebenkosten.entities.Invoice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query

interface InvoiceRepository :
    JpaRepository<Invoice, Long>,
    JpaSpecificationExecutor<Invoice> {

    @Query("select i from ContractInvoice i where i.contract.id = :contractId")
    fun findAllByContractId(contractId: Long): List<ContractInvoice>
}
