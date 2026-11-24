package nl.itzitzo.auth.gateway.domain

sealed interface AuthGatewayException {
  val message: String
  val details: Map<String, Any?>?

  data class NotNullException(
    override val message: String,
    override val details: Map<String, Any?>? = null,
  ) : RuntimeException(message),
    AuthGatewayException

  data class InvalidSessionException(
    override val message: String,
    override val details: Map<String, Any?>? = null,
  ) : RuntimeException(message),
    AuthGatewayException

  data class InvalidCrypt(
    override val message: String,
    override val details: Map<String, Any?>? = null,
  ) : RuntimeException(message),
    AuthGatewayException
}
