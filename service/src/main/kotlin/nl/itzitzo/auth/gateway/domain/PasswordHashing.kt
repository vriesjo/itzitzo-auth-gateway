package nl.itzitzo.auth.gateway.domain

import org.springframework.security.crypto.bcrypt.BCrypt

/**
 * Hashes the provided plain text password using BCrypt.
 * The generated hash includes a salt, so the same password will produce different hashes each time.
 * This makes it more secure against rainbow table attacks.
 */
fun hashPassword(plainTextPassword: String): String = BCrypt.hashpw(plainTextPassword, BCrypt.gensalt())

/**
 * Checks if the provided plain text password matches the hashed password.
 * The BCrypt.checkpw function takes care of extracting the salt from the hashed password
 * and using it to hash the plain text password for comparison.
 *
 */
fun checkPassword(
  plainTextPassword: String,
  hashedPassword: String,
): Boolean = BCrypt.checkpw(plainTextPassword, hashedPassword)
