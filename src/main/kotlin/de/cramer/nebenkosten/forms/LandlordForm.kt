package de.cramer.nebenkosten.forms

import de.cramer.nebenkosten.exceptions.BadRequestException
import java.time.Year

data class LandlordForm(
    val firstName: String,
    val lastName: String,
    val street: String,
    val houseNumber: Int,
    val zipCode: String,
    val city: String,
    val country: String? = null,
    val iban: String,
    val start: Year,
    val end: Year? = null,
) {
    fun validate() {
        if (end != null && start > end) {
            throw BadRequestException("error.period.startAfterEnd")
        }
    }
}
