package nl.itzitzo.auth.gateway

data class LoginResponse(
  val httpStatus: Int,
  val sessionDetails: SessionDetails? = null,
)
