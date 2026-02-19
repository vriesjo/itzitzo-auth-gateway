package nl.itzitzo.auth.gateway

data class SignupResponse(
  val httpStatus: Int,
  val user: UserResponse? = null,
)
