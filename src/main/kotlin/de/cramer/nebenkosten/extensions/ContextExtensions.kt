package de.cramer.nebenkosten.extensions

import de.cramer.nebenkosten.security.AppOidcUser
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

val currentUsername: String?
    get() = (SecurityContextHolder.getContext().authentication?.principal as? AppOidcUser)?.name

val currentRequest: HttpServletRequest?
    get() {
        val attributes = RequestContextHolder.getRequestAttributes() as? ServletRequestAttributes ?: return null
        return attributes.request
    }
