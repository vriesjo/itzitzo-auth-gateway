package nl.itzitzo.auth.gateway

data class AuthRequest(
  val email: String,
  val password: String,
)
