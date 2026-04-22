package nl.itzitzo.auth.gateway

data class UserResponse(
  val userId: Int ,
  val email: String,
  val verified: Boolean = false,
)
