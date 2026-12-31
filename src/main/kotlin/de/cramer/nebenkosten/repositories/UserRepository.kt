package de.cramer.nebenkosten.repositories

import de.cramer.nebenkosten.entities.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface UserRepository : JpaRepository<User, String> {

    @Query("select u from User u where u.oidcSubject = :oidcSubject")
    fun findByOidcSubject(oidcSubject: String): User?

    @Query("select u from User u where lower(u.username) = lower(:username)")
    fun findByUsernameIgnoreCase(username: String): User?
}
