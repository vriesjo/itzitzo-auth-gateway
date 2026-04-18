package nl.itzitzo.auth.gateway.helper

import java.time.ZonedDateTime
import java.util.UUID
import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import org.springframework.http.ResponseCookie

// Helper functions to convert between SessionParameters and SessionDetails
fun SessionParameters.createSessionDetails() =
  SessionDetails(
    sessionKey = "$cookieName:$cookieValue",
    userId = userId.toString(),
    authenticated = accessToken != null,
    accessToken = accessToken,
    csrfToken = csrfToken,
    sessionCookieExpiresAt = cookieExpiresAt,
  )

// Helper function to create SessionParameters from ResponseCookie
fun ResponseCookie.createSessionParameters(): SessionParameters =
  SessionParameters(
    cookieName = name,
    cookieValue = value,
    cookieExpiresAt = ZonedDateTime.now().plus(maxAge),
    csrfToken = UUID.randomUUID().toString(),
  )
