package nl.itzitzo.auth.gateway

data class LoginRequest(
  val email: String,
  val password: String,
)

data class SignupRequest(
  val email: String,
  val password: String,
)
