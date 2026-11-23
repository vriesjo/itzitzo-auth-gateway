package nl.itzitzo.auth.gateway.util

import nl.itzitzo.auth.gateway.adapter.inbound.api.WebFluxGlobalException
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.bcrypt.BCrypt
import java.util.Base64
import nl.itzitzo.auth.gateway.domain.AuthGatewayException

// Encodes the input string to Base64 format and returns the encoded string.
fun encodeBase64(input: String): String = Base64.getEncoder().encodeToString(input.toByteArray())

// Decodes the input Base64 string back to its original format and returns the decoded string.
fun decodeBase64(input: String): String {
  try {
    return String(Base64.getDecoder().decode(input))
  } catch (_: Exception) {
    throw AuthGatewayException.InvalidCrypt("decode Base64 issue, most likely invalid input")
  }
}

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
