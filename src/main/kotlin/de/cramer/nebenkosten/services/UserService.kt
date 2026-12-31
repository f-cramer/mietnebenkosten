package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.User
import de.cramer.nebenkosten.repositories.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import kotlin.jvm.optionals.getOrNull

@Service
class UserService(
    private val repository: UserRepository,
) {

    fun saveUser(user: User) {
        repository.save(user)
    }

    fun getUser(username: String): User? = repository.findById(username).getOrNull()

    /**
     * Returns the user of the Keycloak account with the "sub" claim [subject]. The first login finds the user by
     * [preferredUsername] (ignoring case) and links the account; afterwards only the subject counts, so another account
     * with the same username gets no access. Returns `null` if no user belongs to the account.
     */
    @Transactional
    fun linkOidcAccount(subject: String, preferredUsername: String?): User? =
        repository.findByOidcSubject(subject)
            ?: preferredUsername?.let { repository.findByUsernameIgnoreCase(it.trim()) }
                ?.takeIf { it.oidcSubject == null }
                ?.also { it.oidcSubject = subject }
}
