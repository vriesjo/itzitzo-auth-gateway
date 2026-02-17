package nl.itzitzo.auth.gateway.utils

import org.springframework.security.crypto.bcrypt.BCrypt
import java.util.Base64

fun hashPassword(plainTextPassword: String): String = BCrypt.hashpw(plainTextPassword, BCrypt.gensalt())

/**
 * Checks if the provided plain text password matches the hashed password.
 */
fun checkPassword(
  plainTextPassword: String,
  hashedPassword: String,
): Boolean = BCrypt.checkpw(plainTextPassword, hashedPassword)

fun encodeBase64(input: String): String = Base64.getEncoder().encodeToString(input.toByteArray())

fun decodeBase64(input: String): String = String(Base64.getDecoder().decode(input))
