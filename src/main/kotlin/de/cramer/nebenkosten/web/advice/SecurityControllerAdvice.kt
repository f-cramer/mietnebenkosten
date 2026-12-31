package de.cramer.nebenkosten.web.advice

import de.cramer.nebenkosten.extensions.currentUsername
import de.cramer.nebenkosten.extensions.set
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ModelAttribute

@ControllerAdvice
class SecurityControllerAdvice {

    @ModelAttribute
    fun publishUser(
        model: Model,
    ) {
        currentUsername?.let {
            model["user"] = it
        }
    }
}
