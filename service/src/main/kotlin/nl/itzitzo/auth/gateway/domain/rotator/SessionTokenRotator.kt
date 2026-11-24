package nl.itzitzo.auth.gateway.domain.rotator

import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider

class SessionTokenRotator(
  private val jwtTokenProvider: JwtTokenProvider,
) {
  sealed interface RotationResult {
    data object NotNeeded : RotationResult

    data class Rotated(
      val accessToken: String,
      val refreshToken: String?,
    ) : RotationResult

    data object SessionInvalid : RotationResult
  }

  fun rotate(
    userName: String,
    accessToken: String?,
    refreshToken: String?,
    sessionId: String,
  ): RotationResult {
    val isAccessValid =
      accessToken
        ?.let(jwtTokenProvider::validateToken)
        ?: false

    if (isAccessValid) {
      return RotationResult.NotNeeded
    }

    val isRefreshValid =
      refreshToken
        ?.let(jwtTokenProvider::validateToken)
        ?: false

    if (!isRefreshValid) {
      return RotationResult.SessionInvalid
    }

    val newAccessToken =
      jwtTokenProvider.createToken(
        userName = userName,
        userRoles = mapOf("auth" to "ROLE_USER"),
        tokenType = JwtTokenProvider.TokenType.ACCESS,
        sessionId = sessionId,
      )

    return RotationResult.Rotated(
      accessToken = newAccessToken,
      refreshToken = refreshToken,
    )
  }
}
