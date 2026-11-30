package nl.itzitzo.auth.gateway

data class TokenResponse(
  val httpStatus: Int,
  val userId: Int? = null,
  val authenticated: Boolean = false,
  val accessToken: String? = null,
)
