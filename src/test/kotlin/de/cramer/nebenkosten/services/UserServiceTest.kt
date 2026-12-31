package de.cramer.nebenkosten.services

import de.cramer.nebenkosten.entities.User
import de.cramer.nebenkosten.repositories.UserRepository
import de.cramer.nebenkosten.testsupport.IntegrationTest
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException

@IntegrationTest
class UserServiceTest @Autowired constructor(
    private val userService: UserService,
    private val userRepository: UserRepository,
    private val entityManager: EntityManager,
) {
    @Test
    fun `first login links the account by username ignoring case`() {
        userService.saveUser(User("Erika"))
        assertEquals("Erika", userService.linkOidcAccount("sub-1", " erika ")?.username)
        entityManager.flush()
        entityManager.clear()
        assertEquals("sub-1", userService.getUser("Erika")?.oidcSubject)
    }

    @Test
    fun `later logins only use the subject`() {
        userService.saveUser(User("erika", "sub-1"))
        assertEquals("erika", userService.linkOidcAccount("sub-1", "renamed")?.username)
    }

    @Test
    fun `another account with the same username is rejected`() {
        userService.saveUser(User("erika", "sub-1"))
        assertNull(userService.linkOidcAccount("sub-2", "erika"))
        assertEquals("sub-1", userService.getUser("erika")?.oidcSubject)
    }

    @Test
    fun `unknown account is rejected and not created`() {
        assertNull(userService.linkOidcAccount("sub-1", "unknown"))
        assertNull(userService.getUser("unknown"))
    }

    @Test
    fun `account without username is not linked`() {
        userService.saveUser(User("erika"))
        assertNull(userService.linkOidcAccount("sub-1", null))
    }

    @Test
    fun `usernames that only differ in case are not possible`() {
        userRepository.saveAndFlush(User("erika"))
        assertThrows<DataIntegrityViolationException> { userRepository.saveAndFlush(User("Erika")) }
    }
}
