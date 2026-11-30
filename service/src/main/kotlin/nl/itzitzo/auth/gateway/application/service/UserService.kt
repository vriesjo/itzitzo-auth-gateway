package nl.itzitzo.auth.gateway.domain.application

import io.github.oshai.kotlinlogging.KotlinLogging
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.EmailUserQuery
import nl.itzitzo.auth.gateway.domain.model.SessionParameters
import nl.itzitzo.auth.gateway.domain.model.UserAuthentication
import nl.itzitzo.auth.gateway.domain.model.UserDeleteResult
import nl.itzitzo.auth.gateway.domain.model.UserIdQuery
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserLogoutResult
import nl.itzitzo.auth.gateway.domain.model.UserQuery
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.domain.provider.JwtTokenProvider
import nl.itzitzo.auth.gateway.infra.outbound.cache.VerifyTokenRepository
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
  private val verifyTokenRepository: VerifyTokenRepository,
  private val telemetry: OperationTelemetry,
) {
  private val logger = KotlinLogging.logger {}

  suspend fun login(
    email: String,
    password: String,
    exchange: ServerWebExchange,
  ): UserLoginResult =
    telemetry.span("UserService.login") {
      val userByEmail = userRepository.findUser(EmailUserQuery(email))
      if (userByEmail == null) {
        logger.warn { "Login failed: user not found" }
        return@span UserLoginResult.UserNotFound
      }

      if (!checkPassword(password, userByEmail.password)) {
        logger.warn { "Login failed: password invalid for userId: ${userByEmail.id}" }
        return@span UserLoginResult.UserPasswordInvalid
      }

      if (userByEmail.verified == false) {
        logger.warn { "Login failed: user not verified for userId: ${userByEmail.id}" }
        return@span UserLoginResult.UserNotVerified
      }

      val sessionParameters = sessionService.replaceAnonymousSession(exchange)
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
      logger.info { "Logged in userId: ${userByEmail.id}" }
      UserLoginResult.UserLoginSuccess(authentication)
    }

  suspend fun issueAccessToken(
    email: String,
    password: String,
  ): UserLoginResult =
    telemetry.span("UserService.issueAccessToken") {
      val userByEmail = userRepository.findUser(EmailUserQuery(email))
      if (userByEmail == null) {
        logger.warn { "Access token request failed: user not found" }
        return@span UserLoginResult.UserNotFound
      }
      if (!checkPassword(password, userByEmail.password)) {
        logger.warn { "Access token request failed: password invalid for userId: ${userByEmail.id}" }
        return@span UserLoginResult.UserPasswordInvalid
      }
      if (userByEmail.verified == false) {
        logger.warn { "Access token request failed: user not verified for userId: ${userByEmail.id}" }
        return@span UserLoginResult.UserNotVerified
      }
      val accessToken =
        jwtTokenProvider.createToken(
          userByEmail.username,
          mapOf("auth" to "ROLE_USER"),
          JwtTokenProvider.TokenType.ACCESS,
        )
      logger.info { "Issued access token for userId: ${userByEmail.id}" }
      UserLoginResult.UserLoginSuccess(
        UserAuthentication(
          userId = userByEmail.id,
          accessToken = accessToken,
          email = email,
        ),
      )
    }

  suspend fun signup(
    email: String,
    password: String,
  ): UserSignupResult =
    telemetry.span("UserService.signup") {
      try {
        val userId = userRepository.createUser(email, password)
        val rawToken = verifyTokenRepository.issue(userId, email)
        logger.info { "Signed up unverified userId: $userId" }
        UserSignupResult.UserUnverifiedSignupSuccess(
          UserAuthentication(userId = userId, email = email),
          redirectUrl = "/gateway/verify?token=$rawToken",
        )
      } catch (exception: Exception) {
        logger.warn(exception) { "Signup failed" }
        UserSignupResult.UserUnVerifiedSignupFailed
      }
    }

  suspend fun verify(rawToken: String): UserVerifyResult =
    telemetry.span("UserService.verify") {
      val record = verifyTokenRepository.consume(rawToken)
      if (record == null) {
        logger.warn { "Verify failed: token not found" }
        return@span UserVerifyResult.UserVerifyFailed
      }
      if (record.purpose != "verify") {
        logger.warn { "Verify failed: unexpected token purpose for userId: ${record.userId}" }
        return@span UserVerifyResult.UserVerifyFailed
      }
      val user =
        userRepository.findUser(UserIdQuery(record.userId))
          ?: userRepository.findUser(EmailUserQuery(record.email))
      if (user == null) {
        logger.warn { "Verify failed: user not found for userId: ${record.userId}" }
        return@span UserVerifyResult.UserVerifyFailed
      }
      if (user.verified == true) {
        logger.warn { "Verify failed: user already verified for userId: ${user.id}" }
        return@span UserVerifyResult.UserVerifyFailed
      }
      try {
        if (userRepository.verifyUser(user.email)) {
          logger.info { "Verified userId: ${user.id}" }
          UserVerifyResult.UserVerifySuccess
        } else {
          logger.warn { "Verify failed: user was not updated for userId: ${user.id}" }
          UserVerifyResult.UserVerifyFailed
        }
      } catch (exception: Exception) {
        logger.warn(exception) { "Verify failed for userId: ${user.id}" }
        UserVerifyResult.UserVerifyFailed
      }
    }

  fun logout(exchange: ServerWebExchange): UserLogoutResult =
    telemetry.spanBlocking("UserService.logout") {
      sessionService.deleteSession(exchange)
      logger.info { "Logged out user" }
      UserLogoutResult.UserLogoutSuccess
    }

  suspend fun delete(sessionParameters: SessionParameters) {
    telemetry.span("UserService.delete") {
      sessionParameters.userId
        ?.let { id ->
          userRepository.deleteUser(id)
          logger.info { "Deleted userId: $id" }
          // also remove token from store or blacklist it
          UserDeleteResult.UserDeleteFailed
        }
        ?: run {
          logger.warn { "Delete skipped: session has no user id" }
          UserDeleteResult.UserDeleteSuccess
        }
    }
  }

  suspend fun findUsersByQuery(query: UserQuery): List<UserResponse> =
    telemetry.span("UserService.findUsersByQuery") {
      val users =
        userRepository.findUsersByQuery(query).map { user ->
          UserResponse(
            userId = user.id,
            email = user.email,
            verified = user.verified ?: false,
          )
        }
      logger.debug { "Found ${users.size} users" }
      users
    }

  suspend fun count(query: UserQuery): Int =
    telemetry.span("UserService.count") {
      val total = userRepository.count(query)
      logger.debug { "Counted $total users" }
      total
    }

  suspend fun getUserSummary(): UserSummaryResponse =
    telemetry.span("UserService.getUserSummary") {
      val summary =
        UserSummaryResponse(
          activeUsers = userRepository.count(VerifiedUserQuery(true)),
          expiredSignups = userRepository.count(VerifiedUserQuery(false)),
        )
      logger.debug { "User summary activeUsers=${summary.activeUsers} expiredSignups=${summary.expiredSignups}" }
      summary
    }
}
