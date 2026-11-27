package nl.itzitzo.auth.gateway.domain.application

import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.EmailUserQuery
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import nl.itzitzo.auth.gateway.domain.model.UserAuthentication
import nl.itzitzo.auth.gateway.domain.model.UserDeleteResult
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserQuery
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.util.checkPassword
import org.springframework.stereotype.Service
import org.springframework.web.server.ServerWebExchange

/** * UserService is a service class that contains the business logic for user-related operations
 * such as login, signup, verification, logout, and user retrieval.
 *
 * It interacts with the UserRepository for database operations and uses JwtTokenProvider for token management.
 */
@Service
class UserService(
  private val userRepository: UserRepository,
  private val sessionService: SessionService,
  private val jwtTokenProvider: JwtTokenProvider,
  private val telemetry: OperationTelemetry,
) {
  suspend fun login(
    email: String,
    password: String,
    sessionParameters: SessionParameters,
  ): UserLoginResult =
    telemetry.span("UserService.login") {
      val userByEmail = userRepository.findUser(EmailUserQuery(email)) ?: return@span UserLoginResult.UserNotFound

      if (!checkPassword(password, userByEmail.password)) {
        return@span UserLoginResult.UserPasswordInvalid
      }

      if (userByEmail.verified == false) {
        return@span UserLoginResult.UserNotVerified
      }

      if (sessionParameters.accessToken == null) {
        val sessionId = "${sessionParameters.cookieName}:${sessionParameters.cookieValue}"
        val accessToken =
          jwtTokenProvider.createToken(
            userByEmail.username,
            mapOf("auth" to "ROLE_USER"),
            JwtTokenProvider.TokenType.ACCESS,
            sessionId,
          )
        val refreshToken =
          jwtTokenProvider.createToken(
            userByEmail.username,
            mapOf("auth" to "ROLE_USER"),
            JwtTokenProvider.TokenType.REFRESH,
          )

        val authentication =
          UserAuthentication(
            userId = userByEmail.id,
            accessToken = accessToken,
            email = email,
            refreshToken = refreshToken,
          )

        sessionParameters.refreshSession(
          authentication.userId,
          authentication.accessToken,
          authentication.refreshToken,
        )
        sessionService.saveSessionDetails(sessionParameters.createSessionDetails())

        UserLoginResult.UserLoginSuccess(authentication)
      } else {
        // If the session already has an access token, we can assume the user is already authenticated
        // and we just need to update the session with the new user information
        UserLoginResult.UserLoginSuccess(
          UserAuthentication(
            userId = userByEmail.id,
            accessToken =
              sessionParameters.accessToken
                ?: error("Access token not found in session parameters, but should be present at this point"),
            email = email,
            refreshToken =
              sessionParameters.refreshToken
                ?: error("Refresh token not found in session parameters, but should be present if access token is present"),
          ),
        )
      }
    }

  suspend fun signup(
    email: String,
    password: String,
  ): UserSignupResult =
    telemetry.span("UserService.signup") {
      try {
        val userId = userRepository.createUser(email, password)
        UserSignupResult.UserUnverifiedSignupSuccess(UserAuthentication(userId = userId, email = email))
      } catch (_: Exception) {
        UserSignupResult.UserUnVerifiedSignupFailed
      }
    }

  suspend fun verify(
    email: String,
    password: String,
  ): UserVerifyResult =
    telemetry.span("UserService.verify") {
      val user = userRepository.findUser(EmailUserQuery(email)) ?: return@span UserVerifyResult.UserVerifyFailed
      if (user.verified == true) {
        return@span UserVerifyResult.UserAlreadyVerified
      }

      if (!checkPassword(password, user.password)) {
        return@span UserVerifyResult.UserVerifyFailed
      }

      try {
        if (userRepository.verifyUser(email)) {
          UserVerifyResult.UserVerifySuccess
        } else {
          UserVerifyResult.UserVerifyFailed
        }
      } catch (_: Exception) {
        UserVerifyResult.UserVerifyFailed
      }
    }

  fun logout(exchange: ServerWebExchange): UserLogoutResult =
    telemetry.spanBlocking("UserService.logout") {
      getSessionParametersAttribute(exchange).accessToken?.let { token ->
        if (jwtTokenProvider.validateToken(token)) {
          UserLogoutResult.UserLogoutFailed
        } else {
          sessionService.expireCookie(exchange)
          UserLogoutResult.UserLogoutSuccess
        }
      }
        ?: UserLogoutResult.UserLogoutFailed
    }

  suspend fun delete(sessionParameters: SessionParameters) {
    telemetry.span("UserService.delete") {
      sessionParameters.userId
        ?.let { id ->
          userRepository.deleteUser(id)
          // also remove token from store or blacklist it
          UserDeleteResult.UserDeleteFailed
        }
        ?: UserDeleteResult.UserDeleteSuccess
    }
  }

  suspend fun findUsersByQuery(query: UserQuery): List<UserResponse> =
    telemetry.span("UserService.findUsersByQuery") {
      userRepository.findUsersByQuery(query).map { user ->
        UserResponse(
          userId = user.id,
          email = user.email,
          verified = user.verified ?: false,
        )
      }
    }

  suspend fun count(query: UserQuery): Int =
    telemetry.span("UserService.count") {
      userRepository.count(query)
    }

  suspend fun getUserSummary(): UserSummaryResponse =
    telemetry.span("UserService.getUserSummary") {
      UserSummaryResponse(
        activeUsers = userRepository.count(VerifiedUserQuery(true)),
        expiredSignups = userRepository.count(VerifiedUserQuery(false)),
      )
    }
}
