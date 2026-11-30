package nl.itzitzo.auth.gateway

data class VerifyResponse(
  val status: String,
  val message: String,
  val redirectUrl: String,
)
