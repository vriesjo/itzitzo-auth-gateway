package nl.itzitzo.auth.gateway.user.dto

data class LoginRequest(
  val email: String,
  val password: String,
)
