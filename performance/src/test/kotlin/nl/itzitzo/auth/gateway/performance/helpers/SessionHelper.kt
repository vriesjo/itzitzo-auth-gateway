package nl.itzitzo.auth.gateway.performance.helpers

import io.gatling.javaapi.core.Session

object SessionHelper {
  const val USER_ID = "userId"
  const val EMAIL = "email"
  const val ACCESS_TOKEN = "accessToken"
  const val SESSION_KEY = "sessionKey"
  const val CSRF_TOKEN = "csrfToken"

  fun requireAttributes(
    session: Session,
    vararg keys: String,
  ): Session {
    for (key in keys) {
      if (!session.contains(key) || session.getString(key).isNullOrBlank()) {
        return session.markAsFailed()
      }
    }
    return session
  }
}
