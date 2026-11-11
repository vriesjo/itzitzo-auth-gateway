package nl.itzitzo.auth.gateway.domain.converter

import nl.itzitzo.auth.gateway.SessionDetails
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import org.springframework.http.ResponseCookie
import java.time.ZonedDateTime
import java.util.UUID

// Helper functions to convert between SessionParameters and SessionDetails
fun SessionParameters.createSessionDetails() =
  SessionDetails(
    sessionKey = "$cookieName:$cookieValue",
    userId = userId,
    authenticated = accessToken != null,
    accessToken = accessToken,
    refreshToken = refreshToken,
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
