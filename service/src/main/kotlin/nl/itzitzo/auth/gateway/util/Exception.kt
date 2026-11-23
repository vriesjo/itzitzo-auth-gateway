package nl.itzitzo.auth.gateway.util

import nl.itzitzo.auth.gateway.domain.AuthGatewayException.NotNullException

inline fun <T : Any> checker(
  value: T?,
  exceptionType: Class<out RuntimeException> = NotNullException::class.java,
  details: () -> Map<String, Any?>? = { emptyMap() },
  lazyMessage: () -> String,
): T =
  if (value == null) {
    val message = lazyMessage()
    val details = details()
    throw exceptionType.getConstructor(String::class.java, Map::class.java).newInstance(message, details)
  } else {
    value
  }
