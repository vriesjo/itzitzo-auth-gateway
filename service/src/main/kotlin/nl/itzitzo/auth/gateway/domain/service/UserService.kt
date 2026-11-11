package nl.itzitzo.auth.gateway.domain.service

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.withContext
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.adapter.inbound.filter.retrieveSessionParameters
import nl.itzitzo.auth.gateway.domain.EmailUserQuery
import nl.itzitzo.auth.gateway.domain.JwtTokenProvider
import nl.itzitzo.auth.gateway.domain.UserQuery
import nl.itzitzo.auth.gateway.domain.VerifiedUserQuery
import nl.itzitzo.auth.gateway.domain.checkPassword
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.UserAuthentication
import nl.itzitzo.auth.gateway.domain.model.UserDeleteResult
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import org.springframework.beans.factory.annotation.Qualifier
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
  @Qualifier("vtDispatcher")
  private val vtDispatcher: CoroutineDispatcher,
) {
  suspend fun login(
    email: String,
    password: String,
    sessionParameters: SessionParameters,
  ): UserLoginResult {
    val userByEmail =
      withContext(vtDispatcher) { userRepository.findUser(EmailUserQuery(email)) } ?: return UserLoginResult.UserNotFound

    if (!checkPassword(password, userByEmail.password)) {
      return UserLoginResult.UserPasswordInvalid
    }

    if (userByEmail.verified == false) {
      return UserLoginResult.UserNotVerified
    }

    return if (sessionParameters.accessToken == null) {
      val accessToken =
        jwtTokenProvider.createToken(userByEmail.username, mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)
      val refreshToken =
        jwtTokenProvider.createToken(userByEmail.username, mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.REFRESH)

      val authentication =
        UserAuthentication(
          userId = userByEmail.id,
          accessToken = accessToken,
          email = email,
          refreshToken = refreshToken,
        )

      sessionParameters.updateSession(
        authentication.userId,
        authentication.accessToken,
        authentication.refreshToken,
      )
      sessionService.saveSession(sessionParameters).awaitSingleOrNull()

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
    try {
      val userId = withContext(vtDispatcher) { userRepository.createUser(email, password) }
      UserSignupResult.UserUnverifiedSignupSuccess(UserAuthentication(userId = userId, email = email))
    } catch (_: Exception) {
      UserSignupResult.UserUnVerifiedSignupFailed
    }

  suspend fun verify(
    email: String,
    password: String,
  ): UserVerifyResult {
    val user = withContext(vtDispatcher) { userRepository.findUser(EmailUserQuery(email)) } ?: return UserVerifyResult.UserVerifyFailed

    if (!checkPassword(password, user.password)) {
      return UserVerifyResult.UserVerifyFailed
    }

    return try {
      if (withContext(vtDispatcher) { userRepository.verifyUser(email) }) {
        UserVerifyResult.UserVerifySuccess
      } else {
        UserVerifyResult.UserVerifyFailed
      }
    } catch (_: Exception) {
      UserVerifyResult.UserVerifyFailed
    }
  }

  fun logout(exchange: ServerWebExchange): UserLogoutResult =
    retrieveSessionParameters(exchange).accessToken?.let { token ->
      if (jwtTokenProvider.validateToken(token)) {
        UserLogoutResult.UserLogoutFailed
      } else {
        sessionService.deleteSessionCookie(exchange)
        UserLogoutResult.UserLogoutSuccess
      }
    }
      ?: UserLogoutResult.UserLogoutFailed

  suspend fun delete(sessionParameters: SessionParameters) {
    sessionParameters.userId
      ?.let { id ->
        withContext(vtDispatcher) { userRepository.deleteUser(id) }
        // also remove token from store or blacklist it
        UserDeleteResult.UserDeleteFailed
      }
      ?: UserDeleteResult.UserDeleteSuccess
  }

  suspend fun findUsersByQuery(query: UserQuery): List<UserResponse> =
    withContext(vtDispatcher) { userRepository.findUsersByQuery(query) }.map { user ->
      UserResponse(
        userId = user.id,
        email = user.email,
        verified = user.verified ?: false,
      )
    }

  suspend fun count(query: UserQuery): Int = withContext(vtDispatcher) { userRepository.count(query) }

  suspend fun getUserSummary(): UserSummaryResponse =
    withContext(vtDispatcher) {
      UserSummaryResponse(
        activeUsers = userRepository.count(VerifiedUserQuery(true)),
        expiredSignups = userRepository.count(VerifiedUserQuery(false)),
      )
    }
}
