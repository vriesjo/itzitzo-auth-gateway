package nl.itzitzo.auth.gateway

data class UserResponse(
  val userId: String = "",
  val email: String = "",
  val verified: Boolean = false,
)
