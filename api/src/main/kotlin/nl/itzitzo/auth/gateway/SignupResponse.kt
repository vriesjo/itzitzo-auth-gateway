package nl.itzitzo.auth.gateway

data class SignupResponse(
  val httpStatus: Int,
  val redirectUrl: String? = null,
  val user: UserResponse? = null,
)
