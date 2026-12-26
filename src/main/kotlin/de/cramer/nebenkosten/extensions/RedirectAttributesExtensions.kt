package de.cramer.nebenkosten.extensions

import de.cramer.nebenkosten.exceptions.BadRequestException
import de.cramer.nebenkosten.exceptions.ConflictException
import de.cramer.nebenkosten.exceptions.NotFoundException
import org.springframework.web.servlet.mvc.support.RedirectAttributes

/**
 * Adds the [error] code and the reason of the [exception] to the redirect URL.
 *
 * Only the messages of our own exceptions are passed on. Others (e.g. database errors) can contain technical details or personal data,
 * which must not get into URLs and access logs.
 */
fun RedirectAttributes.setError(error: String, exception: Exception) {
    this["error"] = error
    this["errorMessage"] = when (exception) {
        is BadRequestException, is ConflictException, is NotFoundException -> exception.message ?: ""
        else -> ""
    }
}
